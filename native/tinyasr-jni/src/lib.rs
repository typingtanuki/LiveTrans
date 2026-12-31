use std::{fs, path::Path, ptr};

use jni::{
    JNIEnv,
    objects::{JClass, JFloatArray, JString},
    sys::{jboolean, jlong, jstring},
};
use tinyasr::{Event, Models, Options, Session, Word, lid};

struct AsrHandle {
    models: Models,
}

struct LidHandle {
    model: lid::Model,
}

fn java_string(env: &mut JNIEnv<'_>, value: &JString<'_>) -> Option<String> {
    env.get_string(value).ok().map(Into::into)
}

fn write_string(env: &mut JNIEnv<'_>, value: &str) -> jstring {
    env.new_string(value)
        .map_or(ptr::null_mut(), |value| value.into_raw())
}

fn read_audio(env: &mut JNIEnv<'_>, audio: JFloatArray<'_>) -> Option<Vec<f32>> {
    let length = env.get_array_length(&audio).ok()? as usize;
    let mut samples = vec![0.0; length];
    env.get_float_array_region(&audio, 0, &mut samples).ok()?;
    Some(samples)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeCreateLid(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    lid_path: JString<'_>,
    vad_path: JString<'_>,
) -> jlong {
    let Some(lid_path) = java_string(&mut env, &lid_path) else {
        return 0;
    };
    let Some(vad_path) = java_string(&mut env, &vad_path) else {
        return 0;
    };
    let Ok(lid_bytes) = fs::read(lid_path) else {
        return 0;
    };
    let Ok(vad_bytes) = fs::read(vad_path) else {
        return 0;
    };
    let Ok(mut model) = lid::Model::from_bytes(&lid_bytes) else {
        return 0;
    };
    if model.set_vad(&vad_bytes).is_err() {
        return 0;
    }
    Box::into_raw(Box::new(LidHandle { model })) as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeCreateAsr(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    asr_path: JString<'_>,
    vad_path: JString<'_>,
) -> jlong {
    let Some(asr_path) = java_string(&mut env, &asr_path) else {
        return 0;
    };
    let Some(vad_path) = java_string(&mut env, &vad_path) else {
        return 0;
    };
    let Ok(models) = Models::load_file(Path::new(&asr_path), Path::new(&vad_path)) else {
        return 0;
    };
    Box::into_raw(Box::new(AsrHandle { models })) as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeLanguages(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jstring {
    if handle == 0 {
        return ptr::null_mut();
    }
    let handle = unsafe { &*(handle as *const AsrHandle) };
    write_string(&mut env, &handle.models.langs().join(","))
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeHasSpeech(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    audio: JFloatArray<'_>,
) -> jboolean {
    if handle == 0 {
        return 0;
    }
    let Some(audio) = read_audio(&mut env, audio) else {
        return 0;
    };
    let handle = unsafe { &*(handle as *const LidHandle) };
    u8::from(
        handle
            .model
            .speech(&audio)
            .is_some_and(|speech| !speech.is_empty()),
    )
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeDetectLanguage(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    audio: JFloatArray<'_>,
    candidates: JString<'_>,
) -> jstring {
    if handle == 0 {
        return ptr::null_mut();
    }
    let Some(audio) = read_audio(&mut env, audio) else {
        return ptr::null_mut();
    };
    let Some(candidates) = java_string(&mut env, &candidates) else {
        return ptr::null_mut();
    };
    let candidate_refs: Vec<&str> = candidates
        .split(',')
        .filter(|candidate| !candidate.is_empty())
        .collect();
    let handle = unsafe { &*(handle as *const LidHandle) };
    match handle.model.detect(&audio, &candidate_refs) {
        Some((language, _probability)) => write_string(&mut env, &language),
        None => ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeTranscribe(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    language: JString<'_>,
    audio: JFloatArray<'_>,
) -> jstring {
    if handle == 0 {
        return ptr::null_mut();
    }
    let Some(language) = java_string(&mut env, &language) else {
        return ptr::null_mut();
    };
    let Some(audio) = read_audio(&mut env, audio) else {
        return ptr::null_mut();
    };
    let handle = unsafe { &*(handle as *const AsrHandle) };
    let Ok(mut session) = Session::new(&handle.models, &language, Options::default()) else {
        return ptr::null_mut();
    };
    let mut text = String::new();
    collect_text(session.push(&audio), &mut text);
    collect_text(session.finish(), &mut text);
    write_string(&mut env, text.trim())
}

fn collect_text(events: Vec<Event>, output: &mut String) {
    for event in events {
        match event {
            Event::Commit(words) => append_words(&words, output),
            Event::Replace(words) => {
                output.clear();
                append_words(&words, output);
            }
            Event::Partial { .. } | Event::Eou { .. } => {}
        }
    }
}

fn append_words(words: &[Word], output: &mut String) {
    for word in words {
        if !output.is_empty() && !word.join {
            output.push(' ');
        }
        output.push_str(&word.text);
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeCloseAsr(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    if handle != 0 {
        drop(unsafe { Box::from_raw(handle as *mut AsrHandle) });
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_org_livetrans_core_TinyAsrNative_nativeCloseLid(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    if handle != 0 {
        drop(unsafe { Box::from_raw(handle as *mut LidHandle) });
    }
}

#[cfg(test)]
mod tests {
    use super::append_words;
    use tinyasr::Word;

    #[test]
    fn joins_words_with_language_specific_spacing() {
        let words = vec![
            Word {
                text: "hello".into(),
                start: 0.0,
                end: 0.1,
                join: false,
            },
            Word {
                text: "world".into(),
                start: 0.1,
                end: 0.2,
                join: false,
            },
            Word {
                text: "你".into(),
                start: 0.2,
                end: 0.3,
                join: true,
            },
        ];
        let mut text = String::new();
        append_words(&words, &mut text);
        assert_eq!(text, "hello world你");
    }
}
