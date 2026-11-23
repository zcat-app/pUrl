use jni::objects::JClass;
use jni::sys::jstring;
use jni::JNIEnv;
use nym_sdk::mixnet::{NetworkRequesterSelector, Socks5MixnetClient};
use std::ptr;
use std::sync::{Mutex, OnceLock};
use std::sync::atomic::{AtomicI32, Ordering};
use tokio::runtime::Runtime;

struct Session {
    runtime: Runtime,
    client: Option<Socks5MixnetClient>,
    attempted: bool,
}

static SESSION: OnceLock<Mutex<Session>> = OnceLock::new();
// Observation only: never acquire SESSION's potentially blocked startup mutex.
static STAGE: AtomicI32 = AtomicI32::new(0);
static VERIFIER_WARNINGS: Mutex<String> = Mutex::new(String::new());
static VERIFIER_LOGGER: VerifierLogger = VerifierLogger;

// Capture only this process's bounded certificate-verifier warnings.
struct VerifierLogger;
impl log::Log for VerifierLogger {
    fn enabled(&self, metadata: &log::Metadata) -> bool {
        metadata.level() <= log::Level::Warn
            && metadata.target().starts_with("rustls_platform_verifier")
    }
    fn log(&self, record: &log::Record) {
        if !self.enabled(record.metadata()) { return; }
        if let Ok(mut messages) = VERIFIER_WARNINGS.lock() {
            if messages.len() < 4096 {
                messages.extend(record.args().to_string().chars().take(1024));
                messages.push('\n');
            }
        }
    }
    fn flush(&self) {}
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nymprobe_NymNative_initializeVerifier(
    mut env: jni_verifier::EnvUnowned,
    _: jni_verifier::objects::JClass,
    context: jni_verifier::objects::JObject,
) {
    let _ = log::set_logger(&VERIFIER_LOGGER);
    log::set_max_level(log::LevelFilter::Warn);
    env.with_env(|env| rustls_platform_verifier::android::init_with_env(env, context))
        .resolve::<jni_verifier::errors::ThrowRuntimeExAndDefault>();
}

fn start() -> Result<String, String> {
    let session = SESSION.get_or_init(|| {
        Mutex::new(Session {
            runtime: Runtime::new().expect("diagnostic runtime"),
            client: None,
            attempted: false,
        })
    });
    let mut session = session.lock().map_err(|_| "native session poisoned")?;
    if session.attempted {
        return Err("one startup attempt per diagnostic process".into());
    }
    session.attempted = true;
    let (client, requester) = session.runtime.block_on(async {
        STAGE.store(2, Ordering::SeqCst);
        let requester = NetworkRequesterSelector::any().resolve().await?;
        STAGE.store(3, Ordering::SeqCst);
        let client = Socks5MixnetClient::connect_with(
            NetworkRequesterSelector::exact(requester.to_string())?,
            Some("127.0.0.1:31561".parse().expect("literal loopback")),
        )
        .await?;
        Ok::<_, nym_sdk::Error>((client, requester.to_string()))
    }).map_err(|error| {
        STAGE.store(-1, Ordering::SeqCst);
        let details = VERIFIER_WARNINGS.lock().map(|messages| messages.clone()).unwrap_or_default();
        format!("{error}; verifier: {details}")
    })?;
    let result = serde_json::json!({
        "endpoint": client.socks5_url(),
        "requester": requester,
        "sdk": "1.21.6",
        "identity": "ephemeral"
    }).to_string();
    session.client = Some(client);
    STAGE.store(4, Ordering::SeqCst);
    Ok(result)
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nymprobe_NymNative_stage(
    _: JNIEnv, _: JClass,
) -> jni::sys::jint {
    STAGE.load(Ordering::SeqCst)
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nymprobe_NymNative_start(
    mut env: JNIEnv,
    _: JClass,
) -> jstring {
    match start() {
        Ok(result) => match env.new_string(result) {
            Ok(value) => value.into_raw(),
            Err(_) => ptr::null_mut(),
        },
        Err(error) => {
            let _ = env.throw_new("java/io/IOException", error);
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nymprobe_NymNative_stop(
    mut env: JNIEnv,
    _: JClass,
) {
    if let Some(session) = SESSION.get() {
        match session.lock() {
            Ok(mut session) => {
                if let Some(client) = session.client.take() {
                    session.runtime.block_on(client.disconnect());
                }
            }
            Err(_) => { let _ = env.throw_new("java/io/IOException", "native session poisoned"); }
        }
    }
}
