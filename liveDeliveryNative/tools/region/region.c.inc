// Internal collector path. Use this TU's existing Source method/class IDs and
// the pinned Seq frame/ref/exception path. Never retain destination.ptr.
struct purl_Source_read_region_return purl_Source_read_region(int32_t refnum, int64_t operation, int64_t sourceGeneration, int64_t offset, nbyteslice destination) {
 JNIEnv *env = go_seq_push_local_frame(4);
 jobject o = go_seq_from_refnum(env, refnum, proxy_class_deliverycore_Source, proxy_class_deliverycore_Source_cons);
 jobject exc = go_seq_get_exception(env);
 purl_Source_read_region_return result = {-1, 0};
 if (exc == NULL && o != NULL && destination.ptr != NULL && destination.len > 0 && destination.len <= 32768) {
  jbyteArray array = (*env)->CallObjectMethod(env, o, mid_Source_Read, (jlong)operation, (jlong)sourceGeneration, (jlong)offset, (jint)destination.len);
  exc = go_seq_get_exception(env);
  if (exc == NULL) {
   result.count = array == NULL ? 0 : (*env)->GetArrayLength(env, array);
   exc = go_seq_get_exception(env);
   if (exc == NULL && result.count > 0 && result.count <= destination.len) {
    (*env)->GetByteArrayRegion(env, array, 0, result.count, (jbyte *)destination.ptr);
    exc = go_seq_get_exception(env);
   }
  }
 }
 // Convert a captured/cleared exception exactly once, like the ordinary proxy.
 if (exc != NULL) result.count = -1;
 result.exception = go_seq_to_refnum(env, exc);
 go_seq_pop_local_frame(env);
 return result;
}

// Concrete final Android adapter only. This is invoked on a Java caller thread,
// so class lookup uses that caller's loader. Worker callbacks use its Seq object.
JNIEXPORT jobject JNICALL
Java_crypto_crab_app_purl_live_OwnedReceiveAdapter_captureNative(JNIEnv *env, jobject adapter, jstring code, jboolean confirmed) {
 jclass expected = (*env)->FindClass(env, "crypto/crab/app/purl/live/OwnedReceiveAdapter");
 jclass actual = (*env)->GetObjectClass(env, adapter);
 if (expected == NULL || actual == NULL || !(*env)->IsSameObject(env, expected, actual) || code == NULL || confirmed != JNI_TRUE) return NULL;
 jsize length = (*env)->GetStringLength(env, code);
 if (length < 1 || length > 255) return NULL;
 jchar characters[255]; uint8_t ascii[255]; int64_t facts[19];
 (*env)->GetStringRegion(env, code, 0, length, characters);
 if ((*env)->ExceptionCheck(env)) return NULL;
 for (jsize i = 0; i < length; i++) { if (characters[i] > 127) return NULL; ascii[i] = (uint8_t)characters[i]; }
 jfieldID client_field = (*env)->GetFieldID(env, actual, "nativeClient", "Ldeliverycore/Client;");
 jfieldID facts_field = (*env)->GetFieldID(env, actual, "identity", "[J");
 if (client_field == NULL || facts_field == NULL) return NULL;
 jobject client = (*env)->GetObjectField(env, adapter, client_field);
 jlongArray identity = (*env)->GetObjectField(env, adapter, facts_field);
 if (client == NULL || identity == NULL || (*env)->GetArrayLength(env, identity) != 19) return NULL;
 // jlong is exactly the JNI signed 64-bit field; copy bounded scalar identity
 // to a C stack arena, never retain a Java or Go content pointer.
 jlong original[19]; (*env)->GetLongArrayRegion(env, identity, 0, 19, original);
 if ((*env)->ExceptionCheck(env)) return NULL;
 for (int i = 0; i < 19; i++) facts[i] = (int64_t)original[i];
 int32_t client_ref = go_seq_to_refnum_go(env, client);
 int32_t adapter_ref = go_seq_to_refnum(env, adapter);
 if ((*env)->ExceptionCheck(env)) return NULL;
 struct purl_receive_capture_return result = purl_receive_capture(client_ref, adapter_ref, facts, ascii, length, 1);
 jobject operation = go_seq_from_refnum(env, result.r0, proxy_class_deliverycore_ReceiveOperation, proxy_class_deliverycore_ReceiveOperation_cons);
 jobject exception = go_seq_from_refnum(env, result.r1, proxy_class__error, proxy_class__error_cons);
 go_seq_maybe_throw_exception(env, exception);
 return operation;
}

int64_t purl_receive_call(int32_t refnum, int32_t command, int64_t operation, int64_t generation, int64_t first, int64_t second, void *bytes, int32_t count) {
 JNIEnv *env = go_seq_push_local_frame(8);
 jobject adapter = go_seq_from_refnum(env, refnum, NULL, NULL);
 int64_t result = -1;
 jobject storage = NULL;
 int entered = 0;
 if (adapter == NULL || (*env)->ExceptionCheck(env)) goto finish;
 jclass clazz = (*env)->GetObjectClass(env, adapter);
 jmethodID method = NULL;
 if (clazz == NULL) goto finish;
 if (command == 8) { // Fast publication fence; never MonitorEnter before this.
  method = (*env)->GetMethodID(env, clazz, "nativeFence", "()V");
  if (method != NULL) { (*env)->CallVoidMethod(env, adapter, method); result = 1; }
  goto finish;
 }
 if (command == 3 || command == 4) {
  if (bytes == NULL || (command == 3 && (count < 1 || count > 32768)) || (command == 4 && count != 32)) goto finish;
  jfieldID field = (*env)->GetFieldID(env, clazz, "storage", "Lcrypto/crab/app/purl/live/OwnedInboundStorageAdapter;");
  if (field == NULL) goto finish;
  storage = (*env)->GetObjectField(env, adapter, field);
  if (storage == NULL || (*env)->ExceptionCheck(env) || (*env)->MonitorEnter(env, storage) != JNI_OK) goto finish;
  entered = 1;
  if (command == 3) {
   method = (*env)->GetMethodID(env, clazz, "nativePrepareWrite", "(JJJI)V");
   if (method == NULL) goto finish;
   (*env)->CallVoidMethod(env, adapter, method, (jlong)operation, (jlong)generation, (jlong)first, (jint)count);
   if ((*env)->ExceptionCheck(env)) goto finish;
   jclass storage_class = (*env)->GetObjectClass(env, storage);
   jfieldID frame_field = storage_class == NULL ? NULL : (*env)->GetFieldID(env, storage_class, "frame", "[B");
   if (frame_field == NULL) goto finish;
   jbyteArray frame = (*env)->GetObjectField(env, storage, frame_field);
   if (frame == NULL || (*env)->GetArrayLength(env, frame) != 32768 || (*env)->ExceptionCheck(env)) goto finish;
   (*env)->SetByteArrayRegion(env, frame, 0, count, (jbyte *)bytes);
   if ((*env)->ExceptionCheck(env)) goto finish;
   method = (*env)->GetMethodID(env, clazz, "nativeWritePrepared", "(JJJI)V");
   if (method == NULL) goto finish;
   (*env)->CallVoidMethod(env, adapter, method, (jlong)operation, (jlong)generation, (jlong)first, (jint)count);
   result = 1;
  } else {
   method = (*env)->GetMethodID(env, clazz, "nativePrepareCommit", "(JJJ)V");
   if (method == NULL) goto finish;
   (*env)->CallVoidMethod(env, adapter, method, (jlong)operation, (jlong)generation, (jlong)first);
   if ((*env)->ExceptionCheck(env)) goto finish;
   jfieldID digest_field = (*env)->GetFieldID(env, clazz, "digest", "[B");
   if (digest_field == NULL) goto finish;
   jbyteArray digest = (*env)->GetObjectField(env, adapter, digest_field);
   if (digest == NULL || (*env)->GetArrayLength(env, digest) != 32 || (*env)->ExceptionCheck(env)) goto finish;
   (*env)->SetByteArrayRegion(env, digest, 0, 32, (jbyte *)bytes);
   if ((*env)->ExceptionCheck(env)) goto finish;
   method = (*env)->GetMethodID(env, clazz, "nativeCommit", "(JJJ)J");
   if (method == NULL) goto finish;
   result = (*env)->CallLongMethod(env, adapter, method, (jlong)operation, (jlong)generation, (jlong)first);
  }
  goto finish;
 }
 const char *name = command == 0 ? "nativeBind" : command == 1 ? "nativePrepare" : command == 2 ? "nativeReserve" : command == 5 ? "nativeDrain" : command == 6 ? "nativeAbort" : command == 7 ? "nativeRetired" : NULL;
 if (name == NULL) goto finish;
 const char *signature = command == 2 ? "(JJJJ)V" : command == 7 ? "(JJ)Z" : "(JJ)V";
 method = (*env)->GetMethodID(env, clazz, name, signature);
 if (method == NULL) goto finish;
 if (command == 2) { (*env)->CallVoidMethod(env, adapter, method, (jlong)operation, (jlong)generation, (jlong)first, (jlong)second); result = 1; }
 else if (command == 7) result = (*env)->CallBooleanMethod(env, adapter, method, (jlong)operation, (jlong)generation) == JNI_TRUE ? 1 : 0;
 else { (*env)->CallVoidMethod(env, adapter, method, (jlong)operation, (jlong)generation); result = 1; }
finish:
 // Clear/contain callback exceptions before MonitorExit; never let an exception
 // strand the original synchronous buffer owner or escape a Go worker thread.
 if (go_seq_get_exception(env) != NULL) result = -1;
 if (entered && (*env)->MonitorExit(env, storage) != JNI_OK) result = -1;
 if (go_seq_get_exception(env) != NULL) result = -1;
 go_seq_pop_local_frame(env);
 return result;
}

int32_t purl_receive_event(int32_t refnum, int32_t command, int64_t operation, int64_t first, int64_t second, int32_t offer) {
 JNIEnv *env = go_seq_push_local_frame(5);
 jobject adapter = go_seq_from_refnum(env, refnum, NULL, NULL);
 int32_t result = -1;
 jobject original_offer = NULL;
 if (command == 0) original_offer = go_seq_from_refnum(env, offer, proxy_class_deliverycore_ReceiveOffer, proxy_class_deliverycore_ReceiveOffer_cons);
 if (adapter != NULL && !(*env)->ExceptionCheck(env)) {
  jclass clazz = (*env)->GetObjectClass(env, adapter);
  const char *name = command == 0 ? "nativeOffer" : command == 1 ? "nativeProgress" : command == 2 ? "nativeOutcome" : NULL;
  const char *signature = command == 0 ? "(JLdeliverycore/ReceiveOffer;I)I" : command == 1 ? "(JJJ)I" : "(JI)I";
  jmethodID method = name == NULL || clazz == NULL ? NULL : (*env)->GetMethodID(env, clazz, name, signature);
  if (method != NULL) {
   if (command == 0) result = (*env)->CallIntMethod(env, adapter, method, (jlong)operation, original_offer, (jint)first);
   else if (command == 1) result = (*env)->CallIntMethod(env, adapter, method, (jlong)operation, (jlong)first, (jlong)second);
   else result = (*env)->CallIntMethod(env, adapter, method, (jlong)operation, (jint)first);
  }
 }
 if (go_seq_get_exception(env) != NULL) result = -1;
 go_seq_pop_local_frame(env);
 return result;
}
