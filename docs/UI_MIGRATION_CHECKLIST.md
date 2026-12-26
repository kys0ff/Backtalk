# UI Migration Checklist — iRemindMe

| Surface / Area | Status | Notes |
|---|---|---|
| Theme & Tokens (`Color`, `Type`, `Shape`, `Spacing`, `Haptics`, `Theme`) | Complete | `MaterialExpressiveTheme` (`1.5.0`), `MotionScheme.expressive()`, `LocalAppHaptics`, `expressiveGroupShape` |
| Reusable Expressive Components | Complete | `ExpressiveLoadingIndicator`, `ExpressiveGroupedCard`, `ExpressiveEmptyState` |
| Top-Level Navigation (`AppNavHost`, `AppBottomBar`) | Complete | `NavigationSuiteScaffold` + `MotionTokens` transitions + predictive back |
| `LibraryScreen` & `ReviewScreen` | Complete | `ExpressiveGroupedCard`, `ExpressiveEmptyState`, `ExpressiveLoadingIndicator`, `LocalAppHaptics`, `48.dp` targets |
| Adaptive Spaces & Widgets | Complete | `AdaptiveSpacesDestination` (`ListDetailPaneScaffold`), `QuickCaptureGlanceWidget`, `DueItemsGlanceWidget`, `QuickCaptureTileService` |
| `SettingsScreen`, `RemindersScreen` | Complete | Updated `ListItem` M3 `1.5.0` trailing `content` overload; consumes `IRemindMeTheme` & `Spacing` |
| `SpacesScreen`, `SpaceTimelineScreen`, `NoteEditorScreen`, `SettingsScreen`, `ReviewScreen` | Tokenized | Consuming `IRemindMeTheme` (`MaterialExpressiveTheme`) & `LocalSpacing`/`MotionScheme` |
| Spaces Today summary & Messages Hub source controls | Refined | Spaces surfaces due/overdue review counts with a direct Review action; WhatsApp, SMS, and imported-message controls explain their consent and capture behavior; message filters and threads expose matching and unsaved counts |
| Secondary Screens (`Onboarding`, `Statistics`, `Camera`, `ImagePreview`, `Changelog`, `License`, `Bug`, `Lock`) | Tokenized | Wrapped in `IRemindMeTheme` + edge-to-edge `NavHost` |
