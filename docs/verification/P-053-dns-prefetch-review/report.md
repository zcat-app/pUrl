# P-053 narrow DNS-prefetch investigation — independent review

Date: 2026-10-19. Reviewer: `/root/p053_dns_prefetch_review`, fresh-context
`gpt-6-astra`, high reasoning effort. Actual verdict: **APPROVE — bounded diagnostic
research packet only**, with no blocking findings or missing checks for that
research disposition.

Base: `b28a1c33e07b4569752765784c8054c2487751c1`. Reviewed ten-file packet SHA256:
`0de817811479cd20f054cae20f21639e6e620cde500600131769dbbd399e352d`.
The ignored review capsule preserves the baseline/current manifest, complete
selected patch, input brief and actual returned verdict. The reviewer confirmed
all ten current hashes and executable matches to the second frozen Android run.

The reviewer independently checked both raw captures:28 hint cases, four
compatibility receipts,52 selected sends, no completion marker, and one failed
exact Android method per XML. Re-evaluation correctly rejects both runs. Four
filtered ordinary static cases had zero selected sends, while all ten filtered
dynamic/header/frame holdouts emitted A and AAAA. This supports the negative
conclusion that static filtering does not provide complete DNS containment.

The added SOCKS observer records before the original refusal and grants no
forwarding allowance. The observed Autofill endpoint exists in both baseline and
filtered cases; its identification proves neither payload contents nor transmission
to Google. Actual restored ordinary APK DEX definitions exclude the diagnostic
classes. The reviewer reran all10 Python analyzer/selection checks and the14
preserved helper JVM tests, and independently checked1212 passing ordinary JVM
methods in104 reports plus source/artifact/lint/retirement evidence.

Both Android component gates remain **failed / NOT ADMITTED**. Approval grants no
production response filter, DNS-protection result, SPEC amendment, full-P-053
completion or integration approval. API30/other providers, real Tor/I2P composition,
broader DNS coverage and arbitrary-site compatibility remain unestablished. The
warning stays visible. No additional network trial or endpoint allowance follows.

The review was read-only; it changed no files/staging/Git state and started no
emulator or heavy build. Only completion/review metadata was added after the
reviewed packet. See [the investigation](../P-053-dns-prefetch-suppression.md).
