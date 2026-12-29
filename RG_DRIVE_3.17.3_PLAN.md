# RG Drive 3.17.3 Channel Bug Fix — Structure / Live List

Screenshot proof: New drive created channel 'TeleDrive Good' chatId -1005682140454, error 500.

- [x] 1. Bundled TDLib AAR download, javap CreateNewSupergroupChat constructor + fields order
- [x] 2. Root cause confirm (isForum/isChannel swapped in bundled version?)
- [x] 3. Fix creation by named fields (reflection set by name, no positional guess)
- [x] 4. Dialog/onboarding text: private channel -> private forum group
- [x] 5. Unit test for request fields
- [x] 6. Version 3.17.3 / versionCode 25, build test variant, publish GitHub test-v3.17.3
- [x] 7. Verify download link + exact size
