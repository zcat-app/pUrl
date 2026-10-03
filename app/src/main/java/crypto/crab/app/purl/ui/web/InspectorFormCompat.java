package crypto.crab.app.purl.ui.web;

/**
 * Narrow 1.1.4 compatibility patch, not a replacement HTML form serializer.
 * RequestInspectorOptions appends this after the dependency's recorder script.
 * The option is public; recordFormSubmission and its elements/attributes shape
 * are undocumented internals and must be rechecked at each dependency update.
 */
final class InspectorFormCompat {
    private InspectorFormCompat() { }

    static final String SCRIPT =
            // The dependency ends with a function-expression assignment without a semicolon.
            ";(function () {\n"
            + "  var original = recordFormSubmission;\n"
            + "  recordFormSubmission = function (form) {\n"
            + "    var named = Array.from(form.elements).filter(function (control) {\n"
            + "      return typeof control.name === 'string' && control.name.length > 0;\n"
            + "    });\n"
            + "    var args = Array.prototype.slice.call(arguments);\n"
            + "    args[0] = {elements: named, attributes: form.attributes};\n"
            + "    return original.apply(this, args);\n"
            + "  };\n"
            + "})();";
}
