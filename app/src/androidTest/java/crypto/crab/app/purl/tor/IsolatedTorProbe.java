package crypto.crab.app.purl.tor;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Historical name for opt-in probes requiring their own explicit test profile/process.
 * Also marks the P-036 environment/Suite so one ordinary exclusion avoids lossy comma arguments.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface IsolatedTorProbe { }
