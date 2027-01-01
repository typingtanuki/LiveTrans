use metafac::command_output::SystemCommandRunner;
use std::sync::Arc;

fn main() {
    if std::env::args_os().len() != 1 {
        eprintln!("This APK factory accepts no arguments; its command and gate choices are fixed.");
        std::process::exit(2);
    }
    let repository = match std::env::current_dir() {
        Ok(path) => path,
        Err(error) => {
            eprintln!("Could not resolve the repository root: {error}");
            std::process::exit(1);
        }
    };
    match livetrans_apk_factory::run_factory(&repository, Arc::new(SystemCommandRunner)) {
        Ok(apk) => println!("APK ready: {}", apk.display()),
        Err(error) => {
            eprintln!("{error}");
            std::process::exit(1);
        }
    }
}
