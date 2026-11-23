use crate::worker_slot::WorkerSlot;
use crate::Transport;
use jni::errors::{Error, ThrowRuntimeExAndDefault};
use jni::objects::{JClass, JObject, JString};
use jni::sys::{jboolean, jint, jstring, JNI_FALSE, JNI_TRUE};
use jni::EnvUnowned;
use std::sync::{Mutex, OnceLock};
use std::time::Duration;
use tokio::runtime::Runtime;

static WORKER: Mutex<WorkerSlot<Transport>> = Mutex::new(WorkerSlot::Fresh);
static RUNTIME: OnceLock<Runtime> = OnceLock::new();

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nym_NymNative_initializeVerifier(
    mut env: EnvUnowned,
    _: JClass,
    context: JObject,
) -> jboolean {
    env.with_env(|env| {
        let initialized = rustls_platform_verifier::android::init_with_env(env, context).is_ok();
        Ok::<_, Error>(if initialized { JNI_TRUE } else { JNI_FALSE })
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

fn start(exact_requester: &str, exact_entry: Option<&str>) -> jint {
    if !WORKER.lock().is_ok_and(|mut state| state.claim_start()) {
        return 0;
    }
    let Ok(runtime) = Runtime::new() else {
        return 0;
    };
    if RUNTIME.set(runtime).is_err() {
        return 0;
    }
    let Some(runtime) = RUNTIME.get() else { return 0 };
    let transport = match runtime.block_on(Transport::start(exact_requester, exact_entry, Duration::from_secs(5))) {
        Ok(transport) => transport,
        Err(failure) => return failure as jint,
    };
    let published = match WORKER.lock() {
        Ok(mut state) => state.publish(transport),
        Err(_) => Err(transport),
    };
    if let Err(original) = published {
        runtime.block_on(original.stop());
        return 0;
    }
    port()
}

fn port() -> jint {
    let Ok(state) = WORKER.lock() else { return 0 };
    state.transport().and_then(Transport::endpoint).map_or(0, |endpoint| endpoint.port().into())
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nym_NymNative_start(
    mut env: EnvUnowned,
    _: JClass,
    requester: JString,
) -> jint {
    env.with_env(|env| {
        let requester = requester.mutf8_chars(env).ok().map(|name| name.to_str().into_owned());
        Ok::<_, Error>(requester.as_deref().map_or(0, |requester| start(requester, None)))
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nym_NymNative_startAtGateway(
    mut env: EnvUnowned,
    _: JClass,
    requester: JString,
    entry: JString,
) -> jint {
    env.with_env(|env| {
        let requester = requester.mutf8_chars(env).ok().map(|name| name.to_str().into_owned());
        let entry = entry.mutf8_chars(env).ok().map(|name| name.to_str().into_owned());
        Ok::<_, Error>(match (requester.as_deref(), entry.as_deref()) {
            (Some(requester), Some(entry)) => start(requester, Some(entry)),
            _ => 0,
        })
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nym_NymNative_entryGatewayCatalog(
    mut env: EnvUnowned,
    _: JClass,
) -> jstring {
    env.with_env(|env| {
        let Ok(runtime) = tokio::runtime::Builder::new_current_thread().enable_all().build() else {
            return Ok::<_, Error>(std::ptr::null_mut());
        };
        let result = runtime.block_on(async {
            tokio::time::timeout(Duration::from_secs(20), nym_sdk::mixnet::entry_gateway_catalog()).await
        });
        let Ok(Ok(gateways)) = result else { return Ok(std::ptr::null_mut()) };
        if gateways.len() > 4096 {
            return Ok(std::ptr::null_mut());
        }
        let rows = gateways.into_iter().map(|(identity, country)| {
            format!("{identity}\t{}", country.unwrap_or_default())
        }).collect::<Vec<_>>().join("\n");
        Ok(env.new_string(rows)?.into_raw())
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nym_NymNative_boundPort(
    _: EnvUnowned,
    _: JClass,
) -> jint {
    port()
}

#[no_mangle]
pub extern "system" fn Java_crypto_crab_app_purl_nym_NymNative_stop(
    mut env: EnvUnowned,
    _: JClass,
) {
    env.with_env(|_| {
        // Snapshot under the lock and disconnect outside it.
        let owned = WORKER.lock().ok().and_then(|mut state| state.retire());
        if let (Some(original), Some(runtime)) = (owned, RUNTIME.get()) {
            runtime.block_on(original.stop());
        }
        Ok::<_, Error>(())
    })
    .resolve::<ThrowRuntimeExAndDefault>()
}
