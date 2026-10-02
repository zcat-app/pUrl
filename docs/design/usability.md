# Usability and device compatibility

Status: proposed design. Contract: [U-1](../SPEC.md#u-1-language-choice).

## Problem and direction

The earlier review flagged nested scrolling, fixed heights, crowded debugger actions,
small icon targets, missing descriptions, translation expansion, inconsistent insets,
and different day/night header behavior. Lint and source observations are leads;
actual rendering still needs device checks.

Use available window space to choose an arrangement within the existing Activity/XML
architecture. Candidate layouts are one column for narrow windows, compact controls
for short landscape windows, and side-by-side content for wide windows. Prefer
flexible heights, wrapping labels, accessible action targets, and one primary scroll
region per screen. Preserve drafts, selection, filters, and language across recreation.

## Verification and decisions

Check a narrow phone, ordinary phone, landscape, tablet, and resizable window; include
large fonts, long translated labels, keyboard open, gesture navigation, dark theme,
and accessibility navigation. Record screen/window dimensions, Android version,
locale, font scale, and observed behavior. Screenshots help evaluate layout but do
not prove action reachability or state restoration.

Select one screen per implementation ticket and define visible acceptance before
changing layouts. Retain `en`, `cs`, `es`, and `ru` resource coverage. Choose exact
breakpoints and interaction changes from inspected layouts rather than applying a
blanket tablet scale factor.

The earlier lint report also raised native-library 16 KB alignment concerns for
Realm and Tor. Investigate dependencies and the built artifact on an appropriate
environment as separate compatibility work; documentation does not establish a
release pass or require a dependency replacement by itself.
