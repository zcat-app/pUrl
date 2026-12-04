//go:build tools

// These packages supply templates to the offline JNI binding generator.
package deliverytools

import (
	_ "golang.org/x/mobile/bind"
	_ "golang.org/x/mobile/bind/java"
)
