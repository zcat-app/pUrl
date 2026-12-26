# pURL 2.1.0

Changes since [2.0.0](https://github.com/zcat-app/pUrl/releases/tag/purl-v2.0.0).

## Cleaning and sharing

- Choose which link to clean when a shared message contains a caption or several links. Repeated links stay in their original order.
- Keep valid YouTube timestamps and playlists, and preserve the search terms in Google Maps search links.
- Clear the Home link in one tap. Cleaning asks for confirmation before clearing your work.
- Copy or share plain text while Save and opening actions stay unavailable until the output meets their requirements.
- See exactly which separators were removed in the Original link comparison.

## Visiting sites

- Editing a Home link keeps your route choice for the next visit. If Nym cannot open the edited address, correct the address or choose a supported route. Onion and I2P addresses still use their required routes.
- Choose a Web DNS provider for Direct and Nym visits in Settings. Tor and I2P handle their own addresses. Page hints may still use Android DNS.
- See connection and page wait times, with clearer guidance during I2P setup and recovery.

## Saved links, Library and transfers

- Clear a search in one tap, including after a rename leaves no matches. Search reuses the loaded list while it remains unchanged.
- Review oversized links before choosing a partial export.
- Start sending or receiving a file from Home. Receive explains missing or extra code words, and transfers show byte counts alongside progress.

## Appearance and navigation

- Settings keeps Back and Menu in place when an appearance change is pending.
- Zorro Guide progress dots follow the final instructions on each page. Several controls and messages are easier to read with large text.

## Dependencies

- Updated the embedded Nym SDK and client to 4.0.0, the JPEG decoder to libjpeg-turbo 3.2.2 and the archive parser to Apache Mime4j 0.8.16. Refreshed the Android and file transfer libraries.

## Localized release notes

[English](fastlane/metadata/android/en-US/changelogs/11.txt) · [Czech](fastlane/metadata/android/cs-CZ/changelogs/11.txt) · [Spanish](fastlane/metadata/android/es-ES/changelogs/11.txt) · [Russian](fastlane/metadata/android/ru-RU/changelogs/11.txt)
