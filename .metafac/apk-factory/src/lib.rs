use futures::executor::block_on;
use metafac::command_output::{CommandOutput, CommandOutputOptions, CommandRunner};
use metafac::workflow::{
    FailureKind, WorkflowAction, WorkflowDefinition, WorkflowEffect, WorkflowOperationError,
    WorkflowOutput, WorkflowRunOptions, WorkflowSchema, WorkflowStep, WorkflowTransition,
    run_workflow, validate_workflow,
};
use serde_json::json;
use std::fs::File;
use std::io::Read;
use std::path::{Path, PathBuf};
use std::sync::Arc;

const APK_RELATIVE_PATH: &str = "composeApp/build/outputs/apk/debug/composeApp-debug.apk";
const GRADLE_TIMEOUT_MS: u64 = 20 * 60 * 1_000;
const CARGO_TIMEOUT_MS: u64 = 15 * 60 * 1_000;
const LOG_TAIL_LINES: usize = 30;

#[derive(Clone)]
struct FixedCommand {
    id: &'static str,
    title: &'static str,
    description: &'static str,
    file: PathBuf,
    args: Vec<String>,
    timeout_ms: u64,
}

/// Runs the repository's fixed native and Android gates, then verifies the debug APK.
pub fn run_factory<R>(repository: &Path, runner: Arc<R>) -> Result<PathBuf, String>
where
    R: CommandRunner + Send + Sync + 'static,
{
    let root = repository
        .canonicalize()
        .map_err(|error| format!("Could not resolve repository root: {error}"))?;
    if !root.join("settings.gradle.kts").is_file()
        || !root.join("native/tinyasr-jni/Cargo.toml").is_file()
    {
        return Err("Run the APK factory from the LiveTrans repository root.".into());
    }
    let wrapper = if cfg!(windows) {
        root.join("gradlew.bat")
    } else {
        root.join("gradlew")
    };
    if !wrapper.is_file() {
        return Err(format!("Gradle wrapper is missing: {}", wrapper.display()));
    }

    let workflow = build_workflow(root.clone(), runner)?;
    let options = WorkflowRunOptions {
        output: WorkflowOutput::Silent,
        persistence: None,
        ..WorkflowRunOptions::default()
    };
    block_on(run_workflow(&workflow, json!({}), options))
        .map_err(|error| format!("LiveTrans APK factory failed: {error}"))?;
    Ok(root.join(APK_RELATIVE_PATH))
}

fn build_workflow<R>(root: PathBuf, runner: Arc<R>) -> Result<WorkflowDefinition, String>
where
    R: CommandRunner + Send + Sync + 'static,
{
    let commands = fixed_commands();
    let mut steps = Vec::with_capacity(commands.len() + 1);
    for (index, command) in commands.iter().enumerate() {
        let mut step = WorkflowStep::new(command.title, command.description);
        step.action = Some(command_action(
            root.clone(),
            command.clone(),
            Arc::clone(&runner),
        ));
        if let Some(next) = commands.get(index + 1) {
            step.next = Some(WorkflowTransition::Step(next.title.into()));
        } else {
            step.next = Some(WorkflowTransition::Step("Verify debug APK".into()));
        }
        steps.push(step);
    }

    let mut verify = WorkflowStep::new(
        "Verify debug APK",
        "Require the fixed debug APK path to contain a non-empty APK ZIP file.",
    );
    verify.action = Some(verify_apk_action(root));
    steps.push(verify);

    let mut workflow = WorkflowDefinition::new(
        "LiveTrans debug APK factory",
        "Runs the fixed native and Android quality gates, assembles the debug APK, then verifies the artifact.",
        commands[0].title,
        steps,
    );
    workflow.max_step_executions = Some(commands.len() + 1);
    validate_workflow(&workflow)?;
    Ok(workflow)
}

fn fixed_commands() -> Vec<FixedCommand> {
    vec![
        cargo_command(
            "native-format",
            "Format native code",
            "Check Rust formatting without changing source files.",
            [
                "fmt",
                "--manifest-path",
                "native/tinyasr-jni/Cargo.toml",
                "--",
                "--check",
            ],
        ),
        cargo_command(
            "native-clippy",
            "Lint native code",
            "Run locked Clippy checks for every native target with warnings denied.",
            [
                "clippy",
                "--manifest-path",
                "native/tinyasr-jni/Cargo.toml",
                "--locked",
                "--all-targets",
                "--",
                "-D",
                "warnings",
            ],
        ),
        cargo_command(
            "native-tests",
            "Test native code",
            "Run the locked Rust test suite for the JNI library.",
            [
                "test",
                "--manifest-path",
                "native/tinyasr-jni/Cargo.toml",
                "--locked",
            ],
        ),
        gradle_command(
            "android-unit-tests",
            "Test Android unit tests",
            "Run the fixed shared and Android debug unit-test task.",
            &[":composeApp:testDebugUnitTest"],
        ),
        gradle_command(
            "android-static-checks",
            "Lint Android and run Detekt",
            "Run Android lint with warnings as errors and the repository's strict Detekt rules.",
            &[":composeApp:lintDebug", "detekt"],
        ),
        gradle_command(
            "assemble-debug-apk",
            "Assemble debug APK",
            "Build the debug APK and package the JNI libraries for the supported Android ABIs.",
            &[":composeApp:assembleDebug"],
        ),
    ]
}

fn cargo_command<const N: usize>(
    id: &'static str,
    title: &'static str,
    description: &'static str,
    args: [&'static str; N],
) -> FixedCommand {
    FixedCommand {
        id,
        title,
        description,
        file: PathBuf::from("cargo"),
        args: args.into_iter().map(str::to_owned).collect(),
        timeout_ms: CARGO_TIMEOUT_MS,
    }
}

fn gradle_command(
    id: &'static str,
    title: &'static str,
    description: &'static str,
    tasks: &[&str],
) -> FixedCommand {
    let (file, args) = gradle_invocation(tasks);
    FixedCommand {
        id,
        title,
        description,
        file,
        args,
        timeout_ms: GRADLE_TIMEOUT_MS,
    }
}

#[cfg(not(windows))]
fn gradle_invocation(tasks: &[&str]) -> (PathBuf, Vec<String>) {
    let mut args = vec!["--no-daemon".into(), "--console=plain".into()];
    args.extend(tasks.iter().map(|task| (*task).to_owned()));
    (PathBuf::from("./gradlew"), args)
}

#[cfg(windows)]
fn gradle_invocation(tasks: &[&str]) -> (PathBuf, Vec<String>) {
    let command = std::env::var_os("ComSpec").unwrap_or_else(|| "cmd.exe".into());
    let tasks = tasks.join(" ");
    (
        PathBuf::from(command),
        vec![
            "/d".into(),
            "/s".into(),
            "/c".into(),
            format!("\"gradlew.bat --no-daemon --console=plain {tasks}\""),
        ],
    )
}

fn command_action<R>(root: PathBuf, command: FixedCommand, runner: Arc<R>) -> Arc<WorkflowAction>
where
    R: CommandRunner + Send + Sync + 'static,
{
    let schema = WorkflowSchema::object(Vec::<String>::new(), Vec::<String>::new());
    Arc::new(
        WorkflowAction::new(
            command.id,
            command.title,
            command.description,
            schema.clone(),
            schema,
            move |_, _, _| {
                let root = root.clone();
                let command = command.clone();
                let runner = Arc::clone(&runner);
                Box::pin(async move {
                    let output = runner
                        .run(&CommandOutputOptions {
                            file: command.file.clone(),
                            args: command.args.clone(),
                            cwd: root,
                            tail_lines: Some(LOG_TAIL_LINES),
                            timeout_ms: Some(command.timeout_ms),
                            print_tail: false,
                        })
                        .map_err(|error| {
                            WorkflowOperationError::new(format!(
                                "Could not launch {}: {error}",
                                command.title
                            ))
                        })?;
                    ensure_command_succeeded(&command, &output)?;
                    println!(
                        "PASS: {} ({} output lines)",
                        command.title, output.line_count
                    );
                    Ok(())
                })
            },
        )
        .with_effects([WorkflowEffect::LocalExecution, WorkflowEffect::LocalWrite]),
    )
}

fn ensure_command_succeeded(
    command: &FixedCommand,
    output: &CommandOutput,
) -> Result<(), WorkflowOperationError> {
    let log_reference = if output.output_file.as_os_str().is_empty() {
        String::new()
    } else {
        format!("; full log: {}", output.output_file.display())
    };
    if output.timed_out {
        return Err(WorkflowOperationError::typed(
            FailureKind::Timeout,
            format!("{} exceeded its time limit{log_reference}", command.title),
        ));
    }
    if let Some(code) = &output.launch_error_code {
        let kind = if code == "ENOENT" {
            FailureKind::ToolNotFound
        } else {
            FailureKind::MalformedOutput
        };
        return Err(WorkflowOperationError::typed(
            kind,
            format!(
                "{} could not be launched ({code}){log_reference}",
                command.title
            ),
        ));
    }
    if output.exit_code != 0 {
        return Err(WorkflowOperationError::typed(
            FailureKind::TestFailure,
            format!(
                "{} failed (exit {}){log_reference}\n{}",
                command.title,
                output.exit_code,
                output.tail.join("\n"),
            ),
        ));
    }
    Ok(())
}

fn verify_apk_action(root: PathBuf) -> Arc<WorkflowAction> {
    let schema = WorkflowSchema::object(Vec::<String>::new(), Vec::<String>::new());
    Arc::new(
        WorkflowAction::new(
            "verify-debug-apk",
            "Verify debug APK",
            "Check the expected output is a non-empty APK ZIP file.",
            schema.clone(),
            schema,
            move |_, _, _| {
                let path = root.join(APK_RELATIVE_PATH);
                Box::pin(async move {
                    let metadata = std::fs::metadata(&path).map_err(|error| {
                        WorkflowOperationError::new(format!(
                            "Expected debug APK is missing or unreadable at {}: {error}",
                            path.display()
                        ))
                    })?;
                    if !metadata.is_file() || metadata.len() == 0 {
                        return Err(WorkflowOperationError::new(format!(
                            "Expected a non-empty debug APK at {}",
                            path.display()
                        )));
                    }
                    let mut file = File::open(&path).map_err(|error| {
                        WorkflowOperationError::new(format!(
                            "Could not open debug APK at {}: {error}",
                            path.display()
                        ))
                    })?;
                    let mut signature = [0; 4];
                    file.read_exact(&mut signature).map_err(|error| {
                        WorkflowOperationError::new(format!(
                            "Could not read debug APK signature at {}: {error}",
                            path.display()
                        ))
                    })?;
                    if signature != *b"PK\x03\x04" {
                        return Err(WorkflowOperationError::new(format!(
                            "Debug APK is not a valid ZIP archive at {}",
                            path.display()
                        )));
                    }
                    println!("PASS: debug APK ({} bytes)", metadata.len());
                    Ok(())
                })
            },
        )
        .with_effects([WorkflowEffect::ReadOnly]),
    )
}

#[cfg(test)]
mod tests {
    use super::*;
    use metafac::command_output::CommandOutputError;
    use std::sync::Mutex;

    enum Failure {
        Exit(&'static str),
        Timeout(&'static str),
        Missing(&'static str),
    }

    struct FakeRunner {
        calls: Mutex<Vec<CommandOutputOptions>>,
        failure: Option<Failure>,
        apk_bytes: Option<&'static [u8]>,
    }

    impl FakeRunner {
        fn successful(apk_bytes: Option<&'static [u8]>) -> Self {
            Self {
                calls: Mutex::new(Vec::new()),
                failure: None,
                apk_bytes,
            }
        }

        fn matching_failure(&self, invocation: &str) -> Option<&Failure> {
            self.failure.as_ref().filter(|failure| match failure {
                Failure::Exit(fragment)
                | Failure::Timeout(fragment)
                | Failure::Missing(fragment) => invocation.contains(fragment),
            })
        }
    }

    impl CommandRunner for FakeRunner {
        fn run(&self, options: &CommandOutputOptions) -> Result<CommandOutput, CommandOutputError> {
            let invocation = format!("{} {}", options.file.display(), options.args.join(" "));
            self.calls.lock().unwrap().push(options.clone());
            if let Some(apk_bytes) = self.apk_bytes
                && invocation.contains(":composeApp:assembleDebug")
            {
                let path = options.cwd.join(APK_RELATIVE_PATH);
                std::fs::create_dir_all(path.parent().unwrap()).unwrap();
                std::fs::write(path, apk_bytes).unwrap();
            }
            let failure = self.matching_failure(&invocation);
            Ok(CommandOutput {
                exit_code: i32::from(matches!(failure, Some(Failure::Exit(_)))),
                output_file: PathBuf::new(),
                line_count: if failure.is_some() { 1 } else { 0 },
                tail: if matches!(failure, Some(Failure::Exit(_))) {
                    vec!["simulated command failure".into()]
                } else {
                    Vec::new()
                },
                timed_out: matches!(failure, Some(Failure::Timeout(_))),
                launch_error_code: matches!(failure, Some(Failure::Missing(_)))
                    .then(|| "ENOENT".into()),
            })
        }
    }

    fn test_root() -> tempfile::TempDir {
        let root = tempfile::tempdir().unwrap();
        std::fs::write(
            root.path().join("settings.gradle.kts"),
            "rootProject.name = \"test\"",
        )
        .unwrap();
        std::fs::create_dir_all(root.path().join("native/tinyasr-jni")).unwrap();
        std::fs::write(
            root.path().join("native/tinyasr-jni/Cargo.toml"),
            "[package]\nname = \"fixture\"\nversion = \"0.1.0\"\n",
        )
        .unwrap();
        let wrapper = if cfg!(windows) {
            "gradlew.bat"
        } else {
            "gradlew"
        };
        std::fs::write(root.path().join(wrapper), "fake wrapper").unwrap();
        root
    }

    #[test]
    fn success_runs_all_fixed_gates_in_order_and_returns_the_verified_apk() {
        let root = test_root();
        let runner = Arc::new(FakeRunner::successful(Some(b"PK\x03\x04test debug apk")));

        let apk = run_factory(root.path(), Arc::clone(&runner)).unwrap();

        assert_eq!(apk, root.path().join(APK_RELATIVE_PATH));
        assert!(std::fs::metadata(&apk).unwrap().len() > 0);
        let calls = runner.calls.lock().unwrap();
        assert_eq!(calls.len(), 6);
        let invocations: Vec<_> = calls
            .iter()
            .map(|call| format!("{} {}", call.file.display(), call.args.join(" ")))
            .collect();
        assert!(invocations[0].contains("cargo fmt"));
        assert!(invocations[1].contains("cargo clippy"));
        assert!(invocations[2].contains("cargo test"));
        assert!(invocations[3].contains(":composeApp:testDebugUnitTest"));
        assert!(invocations[4].contains(":composeApp:lintDebug"));
        assert!(invocations[4].contains("detekt"));
        assert!(invocations[5].contains(":composeApp:assembleDebug"));
        assert_eq!(calls[0].timeout_ms, Some(CARGO_TIMEOUT_MS));
        assert_eq!(calls[3].timeout_ms, Some(GRADLE_TIMEOUT_MS));
        assert_eq!(calls[0].tail_lines, Some(LOG_TAIL_LINES));
    }

    #[test]
    fn failed_native_gate_stops_before_gradle() {
        let root = test_root();
        let runner = Arc::new(FakeRunner {
            calls: Mutex::new(Vec::new()),
            failure: Some(Failure::Exit("cargo clippy")),
            apk_bytes: None,
        });

        let error = run_factory(root.path(), Arc::clone(&runner)).unwrap_err();

        assert!(error.contains("simulated command failure"));
        assert_eq!(runner.calls.lock().unwrap().len(), 2);
    }

    #[test]
    fn unavailable_gradle_is_a_visible_tool_failure() {
        let root = test_root();
        let runner = Arc::new(FakeRunner {
            calls: Mutex::new(Vec::new()),
            failure: Some(Failure::Missing("gradlew")),
            apk_bytes: None,
        });

        let error = run_factory(root.path(), runner).unwrap_err();

        assert!(error.contains("could not be launched (ENOENT)"));
    }

    #[test]
    fn timed_out_gate_is_a_visible_failure() {
        let root = test_root();
        let runner = Arc::new(FakeRunner {
            calls: Mutex::new(Vec::new()),
            failure: Some(Failure::Timeout(":composeApp:testDebugUnitTest")),
            apk_bytes: None,
        });

        let error = run_factory(root.path(), runner).unwrap_err();

        assert!(error.contains("exceeded its time limit"));
    }

    #[test]
    fn missing_apk_output_fails_after_all_build_gates() {
        let root = test_root();
        let runner = Arc::new(FakeRunner::successful(None));

        let error = run_factory(root.path(), Arc::clone(&runner)).unwrap_err();

        assert!(error.contains("Expected debug APK is missing"));
        assert_eq!(runner.calls.lock().unwrap().len(), 6);
    }

    #[test]
    fn non_zip_apk_output_fails_after_build_gates() {
        let root = test_root();
        let runner = Arc::new(FakeRunner::successful(Some(b"not a zip")));

        let error = run_factory(root.path(), Arc::clone(&runner)).unwrap_err();

        assert!(error.contains("not a valid ZIP archive"));
        assert_eq!(runner.calls.lock().unwrap().len(), 6);
    }
}
