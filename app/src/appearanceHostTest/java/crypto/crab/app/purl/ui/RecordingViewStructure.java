package crypto.crab.app.purl.ui;

import android.view.ViewStructure;

/**
 * Host fixture: a ViewStructure that records exactly the text, selection offsets and per-line character offsets a View reports to Assist, Autofill
 * and ContentCapture. It is not an Android AssistStructure and proves nothing about a real service; it exposes what the framework hands over.
 */
final class RecordingViewStructure extends ViewStructure {
    CharSequence text, hint, description;
    int selStart = -1, selEnd = -1;
    int[] lineOffsets, lineBaselines;

    @Override public int addChildCount(int a0) { return 0; }
    @Override public void asyncCommit() {  }
    @Override public android.view.ViewStructure asyncNewChild(int a0) { return null; }
    @Override public android.view.autofill.AutofillId getAutofillId() { return null; }
    @Override public int getChildCount() { return 0; }
    @Override public android.os.Bundle getExtras() { return null; }
    @Override public java.lang.CharSequence getHint() { return hint; }
    @Override public java.lang.CharSequence getText() { return text; }
    @Override public int getTextSelectionEnd() { return selEnd; }
    @Override public int getTextSelectionStart() { return selStart; }
    @Override public boolean hasExtras() { return false; }
    @Override public android.view.ViewStructure newChild(int a0) { return null; }
    @Override public android.view.ViewStructure.HtmlInfo.Builder newHtmlInfoBuilder(java.lang.String a0) { return null; }
    @Override public void setAccessibilityFocused(boolean a0) {  }
    @Override public void setActivated(boolean a0) {  }
    @Override public void setAlpha(float a0) {  }
    @Override public void setAutofillHints(java.lang.String[] a0) {  }
    @Override public void setAutofillId(android.view.autofill.AutofillId a0) {  }
    @Override public void setAutofillId(android.view.autofill.AutofillId a0, int a1) {  }
    @Override public void setAutofillOptions(java.lang.CharSequence[] a0) {  }
    @Override public void setAutofillType(int a0) {  }
    @Override public void setAutofillValue(android.view.autofill.AutofillValue a0) {  }
    @Override public void setCheckable(boolean a0) {  }
    @Override public void setChecked(boolean a0) {  }
    @Override public void setChildCount(int a0) {  }
    @Override public void setClassName(java.lang.String a0) {  }
    @Override public void setClickable(boolean a0) {  }
    @Override public void setContentDescription(java.lang.CharSequence a0) { description = a0; }
    @Override public void setContextClickable(boolean a0) {  }
    @Override public void setDataIsSensitive(boolean a0) {  }
    @Override public void setDimens(int a0, int a1, int a2, int a3, int a4, int a5) {  }
    @Override public void setElevation(float a0) {  }
    @Override public void setEnabled(boolean a0) {  }
    @Override public void setFocusable(boolean a0) {  }
    @Override public void setFocused(boolean a0) {  }
    @Override public void setHint(java.lang.CharSequence a0) { hint = a0; }
    @Override public void setHtmlInfo(android.view.ViewStructure.HtmlInfo a0) {  }
    @Override public void setId(int a0, java.lang.String a1, java.lang.String a2, java.lang.String a3) {  }
    @Override public void setInputType(int a0) {  }
    @Override public void setLocaleList(android.os.LocaleList a0) {  }
    @Override public void setLongClickable(boolean a0) {  }
    @Override public void setOpaque(boolean a0) {  }
    @Override public void setSelected(boolean a0) {  }
    @Override public void setText(java.lang.CharSequence a0) { text = a0; selStart = -1; selEnd = -1; }
    @Override public void setText(java.lang.CharSequence a0, int a1, int a2) { text = a0; selStart = a1; selEnd = a2; }
    @Override public void setTextLines(int[] a0, int[] a1) { lineOffsets = a0; lineBaselines = a1; }
    @Override public void setTextStyle(float a0, int a1, int a2, int a3) {  }
    @Override public void setTransformation(android.graphics.Matrix a0) {  }
    @Override public void setVisibility(int a0) {  }
    @Override public void setWebDomain(java.lang.String a0) {  }
}
