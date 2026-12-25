# From the Espresso tests of VLC to Kaspresso

VLC for Android has UI tests of its own, written with plain Espresso: 84 `@Test` in `org.videolan.vlc.gui` at the pinned
commit. This page says what became of each of them. `scripts/migration_check.py` compares it with the upstream sources
in CI: an upstream test without a row, a row without a test or a test case that does not exist fails the build.

**84 tests**: 14 ported, 64 merged, 5 not ported, 1 deferred.

* **ported**: a Kaspresso test of its own checks the same behaviour.
* **merged**: a Kaspresso test checks it together with others. Most of these are settings: one test goes through a whole
  screen, so a new checkbox is one more line in `SettingsCatalogue.kt` and not one more test.
* **not ported**: VLC does not have or does not show it on this device; the reason is in the row.
* **deferred**: still worth a test, there is none yet.

## The baseline

The upstream tests were run once as they are, on the same emulator (API 30, run 51745089620, `suite=upstream` of
`emulator.yml`): 29 passed, 53 failed, 2 were not run, because they ask for Android 8.0 or older.

**A failure there is not a defect of VLC.** The tests had fallen behind the app: they look for settings that have moved to
other screens, for rows by their position and for a navigation that is gone, and some need files on the device that
nothing puts there. The column "Baseline" is that one run; it was not repeated to look for flaky tests.

## What is different in all of them

* **Own data.** A test makes the files, playlists and favorites it needs and takes them away. The originals take what is
  on the device: "row 1", "a folder with Movies in its name".
* **Own settings.** The default is set before the test and the values of the user are put back after it
  (`AppSettingsSnapshot`), so the order of the tests does not matter.
* **The result, not the click.** A setting is read from the screen and from the storage, and again after the screen was
  left. A menu item is used and not only looked at.
* **Conditions, not time.** Kaspresso repeats a check until it holds; `scripts/lint_tests.sh` rejects `Thread.sleep`.
* **Something to look at after a failure.** Steps, a screenshot, a video, the view hierarchy and the log of the device are in
  the Allure report of every test.

## Test by test
### Settings: the first screen (`PreferencesFragmentUITest`, 6)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `PreferencesFragmentUITest.clickOnMediaFolders_openDirectoriesActivity` | passed | merged | TC-017.1 | the folders are opened and used, not only the intent checked |
| `PreferencesFragmentUITest.clickOnToggleRescan_keyToggled` | passed | ported | TC-013.1 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesFragmentUITest.checkPipModeSetting` | passed | merged | TC-014.1 | every option, its text and its value; the chosen one is marked when the list is opened again |
| `PreferencesFragmentUITest.checkHardwareAccelerationSetting` | passed | merged | TC-014.1 | the same |
| `PreferencesFragmentUITest.checkScreenOrientationSetting` | failed | merged | TC-014.1 | the same; the original looks for an option (100) that its own map does not have |
| `PreferencesFragmentUITest.checkPlaybackHistorySetting` | failed | ported | TC-015.2 | the question before the history goes off, and the two play queues that depend on it |

### Settings: interface (`PreferencesUIUITest`, 15)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `PreferencesUIUITest.checkDayNightSetting_followSystemMode` | passed | merged | TC-016.1 | the theme of the screen itself is checked, with the system in dark and in light mode |
| `PreferencesUIUITest.checkDayNightSetting_autoMode` | failed | not ported |  | the option is only in the list for Android 9 and older; the suite runs on Android 11 |
| `PreferencesUIUITest.checkDayNightSetting_lightMode` | passed | merged | TC-016.1 | the theme of the screen itself is checked |
| `PreferencesUIUITest.checkDayNightSetting_darkMode` | passed | merged | TC-016.1 | the theme of the screen itself is checked |
| `PreferencesUIUITest.checkAndroidTvSetting_appDueRestart` | passed | ported | TC-016.3 | the home screen of Android TV really opens; the original checks the result code of the activity |
| `PreferencesUIUITest.checkLocaleSetting` | passed | ported | TC-016.2 | the screen is in the chosen language after a start, and the way back works |
| `PreferencesUIUITest.checkShowAllFilesSetting_dueRestart` | failed | merged | TC-018.4 | the setting has moved to the display settings of the browser; the files in the list are checked |
| `PreferencesUIUITest.checkGroupVideosSetting` | failed | ported | TC-024.1 | has moved to the display settings of the Video tab; the folders and the videos in the list are checked, not only the setting |
| `PreferencesUIUITest.checkSeenVideoMarkerSetting_dueUpdateSeenMedia` | passed | merged | TC-013.2 | changed by a tap, stored, and still there after the settings are opened again; the result code of the activity is not checked |
| `PreferencesUIUITest.checkVideoPlaylistMode` | failed | not ported |  | the row is shown on Android TV only |
| `PreferencesUIUITest.checkShowVideoThumbnailSetting_dueRestart` | passed | merged | TC-013.2 | changed by a tap, stored, and still there after the settings are opened again; the result code of the activity is not checked |
| `PreferencesUIUITest.checkAudioCoverBlurredBackgroundSetting` | failed | merged | TC-023.1 | has moved to the control settings of the audio player, and is opened from there |
| `PreferencesUIUITest.checkLastAudioResumePlayHintSetting` | passed | merged | TC-013.2 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesUIUITest.checkMediaCoverLockscreenSetting` | passed | merged | TC-013.2 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesUIUITest.checkShowAllArtistsSetting` | failed | deferred |  | has moved to the display settings of the Artists tab; needs tracks with an artist, the generated ones have no tags |

### Settings: video (`PreferencesVideoUITest`, 11)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `PreferencesVideoUITest.checkAudioIndividualDelaySetting` | failed | merged | TC-023.2 | has moved to the control settings of the video player, and is opened from there |
| `PreferencesVideoUITest.checkVideoTitleOnTransitionSetting` | failed | merged | TC-023.2 | the same |
| `PreferencesVideoUITest.checkForcePipLegacySetting` | passed | merged | TC-013.3 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesVideoUITest.checkConfirmResumeShowDialogSetting` | failed | merged | TC-023.2 | the checkbox has become a list, "Ask for confirmation to resume"; every option is chosen |
| `PreferencesVideoUITest.checkAudioBoostSetting` | failed | merged | TC-023.2 | has moved to the control settings of the video player, and is opened from there |
| `PreferencesVideoUITest.checkVolumeGestureSetting` | failed | merged | TC-023.2 | the same |
| `PreferencesVideoUITest.checkBrightnessGestureSetting` | failed | merged | TC-023.2 | the same |
| `PreferencesVideoUITest.checkDoubleTapSeekSetting` | failed | merged | TC-023.2 | the same |
| `PreferencesVideoUITest.checkShowSeekButtonSetting` | failed | merged | TC-023.2 | the same |
| `PreferencesVideoUITest.checkKeepScreenOnSetting` | not run | not ported |  | the row is hidden from Android 8 on; the suite runs on Android 11 |
| `PreferencesVideoUITest.checkCloneModeSetting` | passed | merged | TC-013.3 | changed by a tap, stored, and still there after the settings are opened again |

### Settings: subtitles (`PreferencesSubtitlesUITest`, 5)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `PreferencesSubtitlesUITest.checkAutoLoadSubtitleSetting` | passed | merged | TC-013.4 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesSubtitlesUITest.checkSubtitleSizeSetting` | passed | merged | TC-014.3 | every option, its text and its value |
| `PreferencesSubtitlesUITest.checkSubtitleBackgroundSetting` | passed | merged | TC-013.4, TC-015.3 | also the colour and the opacity that appear with it |
| `PreferencesSubtitlesUITest.checkBoldSubtitleSetting` | passed | merged | TC-013.4 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesSubtitlesUITest.checkSubtitleEncodingSetting` | passed | merged | TC-014.3 | every encoding of the list, the original tries two |

### Settings: audio (`PreferencesAudioUITest`, 8)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `PreferencesAudioUITest.checkResumePlaybackAfterCallSetting` | passed | merged | TC-013.5 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesAudioUITest.checkPersistentAudioPlaybackSetting` | passed | merged | TC-013.5 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesAudioUITest.checkDigitalAudioSetting` | passed | merged | TC-013.5 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesAudioUITest.checkPersistAudioRepeatModeSetting` | failed | not ported |  | VLC has no such setting any more: the key is only in this test |
| `PreferencesAudioUITest.checkDetectHeadsetSetting` | passed | merged | TC-013.5 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesAudioUITest.checkResumeOnHeadsetSetting` | passed | merged | TC-013.5 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesAudioUITest.checkAudioDuckingSetting` | not run | not ported |  | the row is hidden from Android 8 on; the suite runs on Android 11 |
| `PreferencesAudioUITest.checkAudioOutputModeSetting` | failed | merged | TC-014.7 | has moved to the Advanced screen; every option of the list the device shows |

### Settings: casting (`PreferencesCastingUITest`, 3)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `PreferencesCastingUITest.checkWirelessCastingSetting` | passed | merged | TC-013.6, TC-015.1 | every row that depends on casting is checked, not one |
| `PreferencesCastingUITest.checkAudioPassthroughSetting` | failed | merged | TC-013.6 | changed by a tap, stored, and still there after the settings are opened again |
| `PreferencesCastingUITest.checkCastingQualitySetting` | passed | merged | TC-014.5 | every option, its text and its value |

### File browser (`FileBrowserFragmentUITest`, 23)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `FileBrowserFragmentUITest.whenAtRoot_checkCorrectAppbarTitle` | failed | merged | TC-008 | the three sections of the first screen |
| `FileBrowserFragmentUITest.whenAtRoot_checkInternalStorageShown` | failed | merged | TC-008 | the storage is found by its name, not as row 1, and opened |
| `FileBrowserFragmentUITest.whenAtRoot_checkQuickAccessShown` | failed | merged | TC-019.1 | the section is there because the test added a favorite, not because of what is on the device |
| `FileBrowserFragmentUITest.whenAtInternalStorage_checkCorrectAppbarTitle` | failed | merged | TC-018.1 | also one level deeper, and all the way back |
| `FileBrowserFragmentUITest.whenAtRoot_checkLongPressOfInternalStorageUpdatesBackgroundAndAppbar` | failed | ported | TC-018.12 | the original expects Delete, which VLC does not offer for a storage |
| `FileBrowserFragmentUITest.whenAtInternalStorage_checkActionMode` | failed | merged | TC-018.11, TC-019.1 | the star and Refresh are used, not only looked at |
| `FileBrowserFragmentUITest.whenAtInternalStorage_checkSortMethods` | failed | merged | TC-018.2 | the order of the files is checked, the original checks the names of the menu items; landscape is not checked here |
| `FileBrowserFragmentUITest.whenAtRoot_checkLongPressAndAddToPlaylistOpenPlaylistBottomSheet` | failed | merged | TC-018.12, TC-020.2 | the playlist is saved and looked at, the original stops at the dialog |
| `FileBrowserFragmentUITest.whenAtRoot_checkOverflowMenuShowsRefresh` | failed | merged | TC-018.11, TC-018.13 | a new file has to appear after Refresh, which is a defect of VLC (FINDINGS, 11); checked in a folder, not on the first screen |
| `FileBrowserFragmentUITest.whenAtRoot_clickContextMenuToOpenContextBottomSheet` | failed | merged | TC-019.2 | the menu of a storage is used, not only counted |
| `FileBrowserFragmentUITest.whenAtRoot_addInternalStorageToFavoriteAndCheckListUpdated` | failed | merged | TC-019.2 | the favorite is looked up by name, and removed again |
| `FileBrowserFragmentUITest.whenAtInternalStorage_checkMultipleSelectionWorks` | failed | merged | TC-018.6 | also the counter and the way out of the selection |
| `FileBrowserFragmentUITest.whenAtInternalStorageAndFolderLongPress_checkAppbar` | failed | merged | TC-018.6 | also what is not offered for a folder |
| `FileBrowserFragmentUITest.whenAtBrowserFolderClickMore_checkContextMenu` | failed | merged | TC-018.5 | the whole list of actions, so an extra one fails as well |
| `FileBrowserFragmentUITest.whenAtMovieFolderAndVideoLongPress_checkAppbar` | failed | merged | TC-018.6 | on files the test has put there |
| `FileBrowserFragmentUITest.whenAtMovieFolderAndVideoClickMore_checkContextMenu` | failed | merged | TC-018.5 | the whole list of actions |
| `FileBrowserFragmentUITest.whenAtInternalStorageAndContainsUnknownFile_checkShownIfSettingIsTrue` | failed | merged | TC-018.4 | the setting is changed on the screen; the original writes a key VLC no longer reads |
| `FileBrowserFragmentUITest.whenAtInternalStorageAndContainsUnknownFile_checkNotShownIfSettingIsFalse` | failed | merged | TC-018.4 | the same |
| `FileBrowserFragmentUITest.whenAtMusicFolderAndAudioClickMore_checkContextMenu` | failed | merged | TC-018.5 | the whole list of actions |
| `FileBrowserFragmentUITest.whenAtRootAndClickedOnItemIcon_multiSelectionModeIsToggled` | failed | merged | TC-018.6 | in a folder, where the rows are the ones the test has made |
| `FileBrowserFragmentUITest.whenAtSomeFolderAndFavorited_checkQuickAccessIsUpdatedAtRoot` | failed | merged | TC-019.1 | the favorite is looked up by name, the original counts rows |
| `FileBrowserFragmentUITest.whenAtSomeQuickAccessFolderAndDefavorited_checkQuickAccessIsUpdatedAtRoot` | failed | merged | TC-019.1 | the same |
| `FileBrowserFragmentUITest.whenAtSomeFolderAndFiltered_checkItemsAreFiltered` | failed | ported | TC-018.3 | which rows are left, what the empty list says, and the way back |

### File picker (`FilePickerFragmentUITest`, 1)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `FilePickerFragmentUITest.whenAtSomeFolder_clickOnHomeIconReturnsBackToRoot` | failed | merged | TC-021.2 | the original never taps the home icon; here Back goes up folder by folder (TC-021.4: up to the storages), and TC-021.1 picks a file |

### Media library folders (`StorageBrowserFragmentUITest`, 4)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `StorageBrowserFragmentUITest.whenAtRoot_checkCorrectAppbar` | passed | merged | TC-017.2 | the menu item is used, not only looked at |
| `StorageBrowserFragmentUITest.whenAtRootClickAddCustomPath_showDialog` | passed | merged | TC-017.2 | the original taps and checks nothing; here a wrong path is refused and a right one is added |
| `StorageBrowserFragmentUITest.whenAtRoot_checkInternalStorageShown` | failed | merged | TC-017.1 | found by its name, not as row 0 |
| `StorageBrowserFragmentUITest.whenAtRoot_togglingInternalStorageWorks` | failed | merged | TC-017.1 | the media leave the library and come back, not only the tick |

### Playlists (`PlaylistFragmentUITest`, 6)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `PlaylistFragmentUITest.whenNoMedia_checkListEmpty` | failed | ported | TC-020.1 | what the empty tab says |
| `PlaylistFragmentUITest.whenPlaylistAddedFromDirectoriesView_checkPlaylistUpdated` | failed | ported | TC-020.2 | also the name that is taken; the original looks for a navigation VLC no longer has |
| `PlaylistFragmentUITest.whenOnePlaylist_checkCardDetails` | failed | ported | TC-020.3 | the number of tracks and their length together |
| `PlaylistFragmentUITest.whenOnePlaylist_checkContextMenuWorks` | failed | ported | TC-020.4 | the whole list of actions; renaming and deleting are TC-020.5 |
| `PlaylistFragmentUITest.whenOnePlaylist_checkLongPressWorks` | failed | ported | TC-020.6 | two playlists selected as well, and the way out |
| `PlaylistFragmentUITest.whenAtRoot_checkAppbarWorks` | failed | merged | TC-020.7 | the order and the search are used; Refresh in the menu of this tab is not checked |

### Tracks of a playlist (`HeaderMediaListActivityUITest`, 2)

| Upstream test | Baseline | Status | Kaspresso | What is different, or why there is none |
|---|---|---|---|---|
| `HeaderMediaListActivityUITest.whenAtTestPlaylist_checkMediaListAndPlayButton` | failed | ported | TC-020.8 | Play is tapped, and the playback service has the whole queue |
| `HeaderMediaListActivityUITest.whenAtTestPlaylist_checkDragMediaWorks` | failed | ported | TC-020.9 | the order is kept after the playlist is opened again; no Thread.sleep |

## Not on this page

`PhoneScreenhotsInstrumentedTest` and `TvScreenhotsInstrumentedTest` take the pictures for the stores,
`org.videolan.vlc.database` and `ConvertersTest` of moviepedia test the database without a screen, and the
`ExampleInstrumentedTest` files are templates of Android Studio.
