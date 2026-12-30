# Rail

Rail is an Android home-screen launcher built around a vertical, letter-indexed list of things the user can open.

## Language

**Launchable**:
Anything the user can open from the launcher (an installed app, a launcher shortcut, a Rail deeplink, or a Folder).
_Avoid_: App (when meaning any launchable), item, entry

**Launchable customization**:
The overrides the user stores for a Launchable key, such as its custom name or Custom icon.
_Avoid_: Name customization (when meaning the whole stored row), app customization

**Custom icon**:
A user-chosen icon for a Launchable that replaces its normal icon: either an icon-pack drawable name, stored by name so pack updates keep it, or a copy of a gallery image stored in Rail's private icons directory. A pack Custom icon is remembered under the Icon pack active when it was chosen — under the System pack when the System pack is active — whichever Icon pack the chosen drawable came from, and draws only while that pack is active, ahead of the Launchable's gallery Custom icon, which draws under every Icon pack while the active pack has no choice of its own; with neither, the normal icon draws. Picking a gallery Custom icon clears the active Icon pack's choice for that Launchable, so the gallery icon draws under that pack while every other pack keeps its choice. Switching Icon packs never deletes a choice, so switching back restores it, and a choice made under the System pack draws only while the System pack is active. Resetting a Custom icon in the Icon picker clears the active pack's choice and the gallery icon and keeps every other pack's choice; Reset custom icons clears every pack's choices and every gallery icon.
_Avoid_: Themed icon, custom image

**Icon picker**:
The bottom sheet that lists the Suggested icons, Original, Gallery and every installed Icon pack and applies a Custom icon or resets it. Picker artwork — the Suggested icons and Icon pack drawable artwork shown to choose from — is never dotted: it draws as Icons, still in the Icon shape and reshaping, until an icon is chosen for a Launchable.
_Avoid_: Icon chooser, theme picker

**Pending gallery pick**:
A Gallery choice the Icon picker is still waiting for. While one is pending, the picker stays open when the host stops, so the Photo Picker result still applies to its owner.
_Avoid_: Open gallery, gallery import (until the image is actually imported)

**Suggested icons**:
The locally computed icons the Icon picker lists above Original, all on the device with nothing leaving it: for an App, its original icon plus, from every installed Icon pack, the icons its appfilter maps to the App's exact component first, then to another component of the App's package, then the distinct drawable names in those appfilter entries that are similar to the App's name; for a Shortcut or Folder, the pack icons whose drawable names are similar to its label. Similarity is one rule for Apps, Shortcuts and Folders: under the Search normalization — case and accents folded, words split at punctuation and underscores — an exact name matches at any word length, otherwise words of three or more characters match as whole words, as a word start or within the Search typo allowance, strongest first with typo matches below prefix matches, capped at 12; a drawable a pack offers at several App tiers appears once, at its strongest.
_Avoid_: Recommended icons, AI suggestions

**Icon pack**:
An installed app that publishes themed icons through a launcher icon-pack intent; Rail may use one globally or read its drawables as Custom icons.
_Avoid_: Theme, icon theme

**System pack**:
The Icon pack choice that uses the system's own icons instead of an installed Icon pack. A pack Custom icon chosen while it is active is remembered under it and draws only while it is active again.
_Avoid_: No Icon pack, default pack

**Icon pack category**:
A heading in an Icon pack's drawable list that groups the icons under it in the Icon picker; a pack without headings shows one untitled category.
_Avoid_: Group, section

**Icon shape**:
The Appearance setting, stored in Room next to the Icon pack, that chooses the outline every App, Icon pack, gallery Custom, Shortcut and Folder icon draws in on Home, the App List, Search and the pickers: the system default, circle, squircle, rounded square or square. It defaults to the system default, which keeps today's look, and a chosen shape applies live because it is part of Coil's memory key; it draws over the Home icon cache's raw icon and never joins that cache's key. Like Icon style, it applies to Launchables and their pickers, not to App Widget picker icons.
_Avoid_: Icon style (when meaning the outline), shape mode

**Reshape old icons**:
The Appearance setting, stored in Room next to the Icon shape and on by default, that fits a non-adaptive App, Icon pack or Shortcut icon scaled onto a plate tinted from the icon itself, clipped to the chosen Icon shape, so it matches adaptive icons beside it. While it is off, such an icon draws as before, clipped to the shape only. Adaptive icons are never plated, Folder and gallery icons are only clipped, and built-in Rail icons are returned unchanged. It applies live because it is part of Coil's memory key; like the Icon shape, it draws over the Home icon cache's raw icon.
_Avoid_: Legacy icon reshaping, reshape legacy icons

**Icon style**:
The Appearance setting, stored in Room next to the Icon pack, that chooses what every Launchable draws as on Home, the App List, Search and the pickers: Icons, the system or Icon pack icon itself, or Dots. It defaults to Icons, which keeps today's look, and applies live because it is part of Coil's memory key; dots draw over the Home icon cache's raw icon. Changing it never changes a Launchable's content description. Like Icon shape, it applies to Launchables and their pickers, not to App Widget picker icons, which are not Launchable icons: a widget's host icon keeps its plain system or Icon pack look whatever the style or shape.
_Avoid_: Icon mode, dot mode (when meaning the whole setting)

**Dots**:
The Icon style that draws every Launchable, App, Shortcut, Folder and Custom icon alike, as a coloured dot through the existing icon pipeline, never as a separate composable. A dot is coloured by the Dot colour setting, inside any Profile badge. A dot is always a circle: Icon shape and Reshape old icons do not apply while Dots is the Icon style, and their rows are hidden in Settings then.
_Avoid_: Dot icons, minimal icons

**Dot colour**:
The Appearance setting, stored in Room next to the Icon style and shown while the Icon style is Dots, that chooses a dot's colour: the icon's dominant colour, the default, or the Accent colour, which follows the Accent colour setting live, Material You included as the wallpaper scheme Rail's Theme mode selects.
_Avoid_: Dot tint, dot color mode

**Auto-fill**:
The Appearance setting, stored in Room next to the Icon pack and off by default, that fills an App the current Icon pack does not cover with the best on-device Suggested icon an installed Icon pack maps to the App's component or package, instead of its system icon; an icon a pack only offers under a similar name never fills, as name matches stay in the Icon picker, and a package-level match in the current Icon pack (another activity of the App) fills before a match in another pack. A Custom icon always wins over an auto-filled icon, a covered App keeps its Icon pack icon, and with the System pack Auto-fill does nothing and its switch is hidden. Auto-fill applies only while the Icon style is Icons, so under Dots it never colours a dot and its switch is hidden then. It applies live because the auto-filled icon takes the suggested pack drawable's place in the icon cache key.
_Avoid_: Auto-fill icons (when meaning the setting), gap filling

**Icons section**:
The section of the Appearance screen holding the Icon pack, Icon style and Dot colour rows, the Icon shape row, Reshape old icons switch and Auto-fill switch while the Icon style is Icons, and the Reset custom icons action.
_Avoid_: Icons settings, Icon settings

**Home icon cache**:
The raw App icons Rail keeps on disk for every icon it draws (Home, the App List, Search and the pickers), keyed by the raw icon's identity, the App's update time, density and request size, so an icon draws without loading its App's resources; an adaptive icon is stored unmasked, the Icon shape, Reshape old icons, Dots and the Profile badge draw over the stored icon and never join its key, and the cache is not versioned; a background revalidation replaces a stored icon whose system icon changed, and the icons drawn from it reload in place.
_Avoid_: Icon disk cache, bitmap cache

**App key**:
The stored identity of an App: its activity component and Profile, which makes each launcher activity in a Profile one App.
_Avoid_: Component key, activity key, package key

**Package representative**:
The App whose launcher activity is the alphabetically first in its package and Profile. It owns the package's Shortcuts and notifications.
_Avoid_: Main app, primary activity

**System App**:
An App preinstalled on the system image; an updated one can be uninstalled back to its factory version.
_Avoid_: Preinstalled app, bundled app

**Removable App**:
A downloaded App or an updated System App, whose package the system lets the user uninstall.
_Avoid_: Downloaded app, uninstallable app

**Profile**:
The personal, work or Private Space profile an App belongs to. Every App belongs to exactly one Profile.
_Avoid_: User, space, account

**Profile token**:
The stored text form of a Profile's user handle, appended to a Launchable key and embedded in a Shortcut key.
_Avoid_: User id, profile suffix

**Profile badge**:
The system-drawn badge on the icon of an App or App Widget that belongs to a non-personal Profile.
_Avoid_: Work badge (when meaning any Profile's badge), Rail badge

**Work profile**:
The managed Profile a device administrator controls, separate from the personal Profile.
_Avoid_: Work user, work space, managed profile

**Paused**:
A Work profile in quiet mode: its Apps stay in place but are greyed out, and tapping one offers to turn work apps on.
_Avoid_: Off, disabled, stopped

**Disabled**:
A Launchable its publisher currently disables, so it cannot open.
_Avoid_: Off, removed

**Suspended**:
An App whose package the system has suspended, as Digital Wellbeing's "Pause app" or a freezer app does. Rail greys its icon, including any Custom icon and Profile badge, while its label, row and place stay as usual, and tapping it still asks the system to launch it, which shows the system's own paused dialog.
_Avoid_: Paused, Disabled, frozen app

**Private Space**:
The hidden Profile Android 15+ provides for Apps the user keeps private, unlocked with the system credential and locked again by the system.
_Avoid_: Private profile, vault, space

**Locked**:
A Private Space in quiet mode: Rail shows only its Private Space container row, unless it is Hidden, and no private Apps anywhere, while keeping their Favorites, Launchable customizations, Header tap actions, Floating button Tap and Swipe-up actions, Added items, Folder members, hidden Shortcuts, Shortcut pins, Standalone shortcuts and the Places of their Pop-ups for when it is Unlocked.
_Avoid_: Off, closed, disabled

**Lock requested**:
A Private Space that Rail has asked the system to Lock, before the system confirms; Rail treats it as Locked until the request settles.
_Avoid_: Pending lock, locking

**Hidden Private Space**:
A Private Space whose container Rail leaves out of the App List and Rail because it is Locked, or a Lock is requested, and the Rail Settings switch or the system's "Hide private space" setting hides it; Unlocking shows it again.
_Avoid_: Invisible space, hidden profile

**Kept key**:
The key of a Launchable or Shortcut that belongs to a Locked Profile Rail still sees, or to a Private Space that has Unlocked but not listed its Apps yet. Stale-key cleanup keeps it until the Profile lists its Apps or is removed, and resolution hides it meanwhile.
_Avoid_: Retained key, stale key

**Restored key**:
A key read from a database that Android cloud backup or device transfer restored. It resolves when its Profile token still matches a current Profile and its Launchable or Shortcut is still available; otherwise stale-key cleanup removes it, except for a Kept key, which survives until its Profile lists its Apps or is removed.
_Avoid_: Backup key, old key

**Activity-alias swap**:
An App switching its launcher activity at runtime through activity aliases, so a key stored under the activity it enabled stops resolving. The stored key resolves the Restored-key way: when exactly one launcher activity of the same package remains in the same Profile, the key resolves to it, keeping its Favorite, Folder place, Pop-up, name, Custom icon and Hidden state; with zero or several remaining, the key behaves as before. When the remaining activity's own key also has a customization row, that row wins entirely over the stored one, while per-pack Custom icons merge per Icon pack, the current key's choice winning for each pack it has one for. Rank by use counts the launches recorded under every stored key resolving to the App, as Home suggestions do. Stale-key cleanup keeps rows resolving this way.
_Avoid_: Icon swap (when meaning the key resolution), alias key

**Stale-key cleanup**:
The one job in `core:data` that classifies the keys stored by Launchable customizations, Favorites, Pop-up owners and items, Header tap actions, Floating button Tap and Swipe-up actions, Standalone shortcuts and Stopped suggestions, then removes the rows whose key's Launchable, Shortcut or Profile is gone. Clearing a Floating button's Tap action leaves the button on as a placeholder, while clearing its Swipe-up action leaves it with no Swipe-up action; each action clears only when its own key is gone, and both clear when both name the same gone key. Each stored row kind only supplies its keys and how to delete them.
_Avoid_: Cleanup paths, stale purge, key sweep

**private App**:
An App that belongs to Private Space. It appears only in the Private Space group while the space is Unlocked, except that a recently installed one also appears in the Recently installed section.
_Avoid_: Private profile app, vault app

**Install in Private Space**:
The action an App's menu offers on an App outside Private Space that is not a System App, while the Private Space is Unlocked. It opens the App's Store page inside the Private Space Profile, so the user can install a private copy without leaving Rail, and tells the user when the system cannot open it.
_Avoid_: Private install, private copy action

**Store page**:
An app market's listing for one package, which Install in Private Space opens through the system's own market activity intent for the Private Space Profile.
_Avoid_: Play Store link, market page

**Folder**:
A Launchable that only opens a Pop-up listing the Launchables the user put in it.
_Avoid_: Group, category, pop-up folder

**Folder member**:
A Launchable the user put in a Folder, shown on its own row inside that Folder's Pop-up.
_Avoid_: Folder item, folder entry

**Pop-up**:
The floating card anchored to a row, or above the Floating button when its Tap action or Swipe-up action is a Folder, opened by swiping an App row, by tapping or swiping a Folder row, or by tapping or swiping up on the Floating button's Folder action, holding that Launchable's shortcuts, added items and, later, widgets and notifications.
_Avoid_: Popup, card menu, long-press menu

**Pop-up row**:
The list a Pop-up's row sits in: Home, an App List group, Recently installed or Search. With its Owner it names one row, so a recently installed App's two rows, in its Initial group and in Recently installed, stay distinct and the open Pop-up follows only the one that opened it, even after that row scrolls away and returns. A Pop-up opened from the Floating button is anchored to the button instead, even when its Owner also has a row.
_Avoid_: Anchor row, source row

**Pop-up card**:
The floating surface of an open Pop-up: its header, Shortcuts, Added items, Notifications, Widget and menu. It is not a Widget.
_Avoid_: Card (when meaning a Widget), pop-up window

**Pop-up editor**:
The Edit Pop-up sheet that hides or shows the Owner's Shortcuts and adds, reorders or removes Added items; it opens the item and Shortcut pickers.
_Avoid_: Popup editor, edit menu

**Pop-up session**:
The card, editor, pickers and Folder actions of one Pop-up host, and the order Back closes them in.
_Avoid_: Popup state, session (alone)

**Pop-up collaborator**:
A shared UI component, not a ViewModel, that a Pop-up host attaches to its Pop-up session: the editor, Add apps and Shortcut pickers, Folder actions, and the card and aggregate contracts that connect them.
_Avoid_: Pop-up ViewModel, popup component

**Shortcut**:
A quick action published by an app, shown in a Pop-up or chosen as the Floating button's Tap or Swipe-up action and run without opening the app's main screen.
_Avoid_: Deep link, quick action

**Shortcut listener**:
The single LauncherApps callback Rail keeps registered while it listens for the Shortcuts of any App, which refreshes only the App whose Shortcuts or package changed.
_Avoid_: Shortcut observer, shortcut callback

**Hidden shortcut**:
A Shortcut the user hid from one App's Pop-up in the Edit Pop-up sheet. It stays hidden if the app removes and later republishes the Shortcut.
_Avoid_: Disabled shortcut, removed shortcut

**Hidden app**:
An App or Standalone shortcut the user hid from the App List with the long-press menu's Hide from App List action. It leaves the App List groups, including the Private Space group, and the Rail marks, while keeping its Favorite, Folder and Added item places, its custom name and Custom icon, and its row in every picker. It still matches Search queries, marked Hidden, unless the Show hidden apps Search setting is off, and is never a Search suggestion. The user unhides it on the Hidden apps screen in Rail Settings. Hiding only tidies the App List; it is not private, because Private Space covers privacy.
_Avoid_: Hidden Launchable, archived app

**Hidden apps screen**:
The Rail Settings screen listing every Hidden app by resolved name and icon, each with an Unhide action, and an empty state when nothing is Hidden. While the Private Space is Locked, its private Apps are left off the screen.
_Avoid_: Hidden app list, unhide menu

**Show hidden apps**:
The Search setting on the Search settings screen that keeps Hidden apps in Search results, marked Hidden. It is on by default; while it is off, Search leaves Hidden apps out of its results. Search suggestions leave Hidden apps out either way.
_Avoid_: Hidden apps filter, hide apps setting

**Standalone shortcut**:
A Shortcut another app asked Rail to add through a Pin request. Rail lists it in the App List and Favorites as its own Launchable instead of keeping it inside a Pop-up.
_Avoid_: Pinned shortcut (when meaning a Standalone shortcut), home screen shortcut

**Shortcut placeholder**:
A stored Shortcut kept so its places are not lost while it cannot resolve: a Standalone shortcut whose Paused or Locked Profile, or a Restore in a Profile Rail still sees, cannot resolve it yet, a Shortcut item a Restore in a Profile Rail still sees cannot resolve yet, or a Floating button Tap or Swipe-up action a Restore in a Profile Rail still sees cannot resolve yet. A Standalone shortcut placeholder appears in the App List and its Favorite or Folder places; a Shortcut item placeholder appears in its Folder or Pop-up; a Shortcut placeholder that is the Floating button's Tap action appears as the button's target, while one that is its Swipe-up action leaves the button as it is and opens its settings on swipe up. Rail shows it under its Package representative's name, or its package name when no Package representative exists, until the Profile resumes or the Shortcut resolves. A placeholder from a Restore stays until it resolves, or the user removes it with Remove shortcut in the App List or its Favorite or with Remove from Pop-up in a Folder or Pop-up, or changes the Floating button's Tap or Swipe-up action, which clears its Shortcut placeholder mark when no other place still holds the Shortcut, and pins or adds the Shortcut again; one whose Profile is gone is removed by stale-key cleanup.
_Avoid_: Paused shortcut, empty shortcut

**Shortcut placeholder mark**:
The mark a Restore leaves on a stored Shortcut key, whether a Standalone shortcut, a Shortcut item or a Floating button Tap or Swipe-up action, so it shows as a Shortcut placeholder while this device cannot resolve it. Rail clears it once the Shortcut resolves, the user removes the placeholder, or its Profile is gone.
_Avoid_: Restored shortcut record, restored mark

**Shortcut pin**:
Keeping a Shortcut pinned with the system so it still opens after its App stops publishing it. Rail pins every Shortcut stored as a Shortcut item, a Standalone shortcut or a Floating button Tap or Swipe-up action, even while the Floating button is off, and releases it only once no stored place still names it; a Locked Profile keeps its Shortcut pins too.
_Avoid_: Pinned shortcut (when meaning the pin), pinned set

**Pin request**:
The system's confirm-pin-shortcut request another app sends to the default launcher, asking it to add a Shortcut.
_Avoid_: Shortcut install, add-to-home request

**Added item**:
A Launchable the user added to a Pop-up from its edit sheet, shown below that Launchable's Shortcuts. A Shortcut added this way is a Shortcut item.
_Avoid_: Pinned app, Pop-up favorite, item

**Shortcut item**:
An added item that is a Shortcut. It stays in the Pop-up while the publishing app still offers it, and is hidden from the Pop-up while the app disables it.
_Avoid_: Pinned shortcut, added shortcut

**Owner**:
The Launchable whose Pop-up is open; the Pop-up shows that Launchable's header, shortcuts and added items.
_Avoid_: Parent, source app, host

**Notification**:
An active system notification belonging to an App, shown in that App's Pop-up and, under an Added item's row or a Folder member's row, inside a Pop-up, and as a Notification preview on its Home or App List row or, for a Folder member, on the Folder's Home or App List row. In an App's Pop-up the Owner's notifications start expanded to their full text, actions and inline reply; a Folder member's or Added item's notifications start collapsed. Either can be toggled when expandable.
_Avoid_: Alert, message (when meaning a notification)

**Notification action**:
A button a Notification offers, including the inline reply field shown when it accepts a RemoteInput.
_Avoid_: Notification button, quick action

**Notification action handler**:
The one `core:data` handler every surface runs a Notification's open, dismiss and action requests through. It keeps no state: a surface owns its Sent Notifications, and each call hands that surface its own reply result, so only the surface that sent a reply shows its couldn't-send message.
_Avoid_: Notification controller, reply manager

**Notification identity**:
A Notification post's key paired with its post time, so a newer post under the same key is a different identity. Rail keys a surface's Sent confirmation and an open Home reply field to it, so a conversation's next message offers a fresh reply.
_Avoid_: Notification id, notification key (when meaning the post)

**Sent Notification**:
A Notification whose inline reply a launcher surface delivered, which that surface's rows show as Sent, keyed by Notification identity. Each surface owns its own Sent Notifications and drops one once the shown Notifications no longer contain it, so a Notification replaced under the same key is not shown as Sent again.
_Avoid_: Sent reply, replied notification, sent set

**Home Notifications**:
The Rail preference, on by default, that shows Notification previews on Home rows; it takes effect only with notification access.
_Avoid_: Home notification rows

**Show notifications in the App List**:
The Rail preference, off by default, that also shows Notification previews on App List rows; it takes effect only while Home Notifications is on and notification access is granted.
_Avoid_: App List notification rows

**Show notifications in Pop-ups**:
The Rail preference, off by default, that shows Notifications in Pop-ups; Folder summaries follow it and count every Notification, and it takes effect only with notification access.
_Avoid_: Pop-up notifications (as a preference name)

**Notification preview**:
The second line of a Home or App List row showing its newest Previewable Notification: the sender or title, the text, the age and how many older Previewable Notifications it has. An App's row shows its own, only while the App is its package's representative; a Folder's row shows the newest across its Folder members and counts the rest, leaving its Paused members out, and a Paused Launchable has none. A Home row shows it only while Home Notifications is on, an App List row only while Show notifications in the App List is also on, and either only with notification access. Swiping it sideways, in either direction, dismisses its Notification when that Notification is clearable. When that Notification accepts a reply, the preview offers an inline reply field and shows Sent once the reply is delivered.
_Avoid_: Notification row, alert line

**Notification traits**:
What decides whether a launcher surface previews a Notification: whether it is ongoing (including a foreground service), silent (its ranked importance is low or minimum, so it makes no sound) or media-style.
_Avoid_: Flags, metadata

**Previewable Notification**:
A Notification Home and the App List preview and count: one whose Notification traits are not ongoing, silent or media-style. Pop-ups apply no such exclusion.
_Avoid_: Unread, important

**Folder summary**:
The second line of a Folder row on Home or in the App List naming the Folder members whose Apps have notifications, leaving Paused members out, with a trailing chevron. It follows the Show notifications in Pop-ups preference and counts every Notification, not only Previewable Notifications, and a Notification preview replaces it while one shows.
_Avoid_: Badge, count, preview

**Favorite**:
A Launchable the user has pinned to Home, held in a user-defined order.
_Avoid_: Pin, starred app, dock

**Home**:
The launcher's default state, showing the Widget Area and Favorites.
_Avoid_: Favorites screen, home page, dashboard

**Floating button**:
The optional, off-by-default button in a bottom corner of Home, inside Home's insets, whose Corner setting chooses the physical bottom-left or bottom-right corner and whose Height setting is the button's vertical offset above its default bottom position. Until a corner is chosen it follows the side opposite the Rail; once chosen, it stays in that physical corner when the Rail changes side or the layout direction changes. On the Rail's side it stays clear of the Rail's touch column, or of a hidden Rail's scrub strip; on any other side it stays clear of a Rail scrub strip there, leaving its plain edge inset where none exists. Home clamps its stored Height when laying out to the Favorites area in the Capped Widget Area layout or Home's height when uncapped, so the button stays inside Home's insets, and caps Home's list bottom padding so a short Home still shows some of its content; laying out never overwrites the stored value. Its Tap action opens an App, Shortcut or Standalone shortcut through the existing launch path, opens a Folder's Pop-up above the button, or runs Open Search, Open App List or the Agenda through the existing entry point for that surface. It also has an optional Swipe-up action, off by default, from the same choices and through the same picker and dispatch as its Tap action, whose own picker adds None to clear it. Its icon is the target's icon, a Folder's included, following the Appearance settings, or the fixed choice's own icon; a fixed choice needs no Launchable, so it shows as soon as Home does. Its Shortcut Tap or Swipe-up action is chosen through the Shortcut picker, is named in its Tap action or Swipe-up action row in Rail Settings, and stays pinned while stored even while the button is off. Its Folder Tap or Swipe-up action is chosen from the picker's Folders, and the Folder's Pop-up belongs to the button rather than a Favorite row for the same Folder. It shows on Home only, hidden in the App List, Search, Edit Favorites, widget editing, Resize and Move Widget Area, and its settings sit in the Gestures section of Rail Settings. With no Tap action set, or when its target is gone (including a deleted Folder), unresolved or a Kept key held by a Locked Profile, it stays on as a placeholder whose tap opens its settings without naming the private App, and long-pressing it opens its settings directly; a disabled Shortcut shows as unavailable, and a restored Shortcut shows its Shortcut placeholder. Swiping up on the button runs its Swipe-up action, or opens its settings when that action's target is gone, unresolved or a Kept key held by a Locked Profile, and never triggers Home's Swipe up, scrolls the list behind it or counts as a tap or long press. TalkBack announces it with its Tap action, offers its settings as an accessibility action and offers the Swipe-up action by name beside it only when one is set.
_Avoid_: Home button, Floating home button, FAB

**Appearance screen**:
The Rail Settings screen holding the Appearance settings, reached from the main Settings screen. It holds the colour, text, font and icon settings, the Icons section and Reset appearance action, and the App List and Rail settings.
_Avoid_: Appearance section, theme settings screen

**Appearance settings**:
Rail's stored look, kept in one Room row and read through AppTheme: Theme mode, Accent colour, Text colour, Text size, Font, Two-font mode, Decorative font, Icon size, Hide status bar and Dim level. Reset appearance restores exactly these.
_Avoid_: Theme settings, look settings

**Theme mode**:
The Appearance setting that chooses Rail's light or dark colour scheme: follow the system, always light, or always dark. It defaults to always dark, matching Rail's look before the setting existed, and applies live.
_Avoid_: Dark mode, theme (alone)

**Accent colour**:
The Appearance setting that replaces the wallpaper scheme's accent roles with a colour the user picks from a palette or enters as a six-digit hex value. It is stored as opaque ARGB, defaults to Material You, and applies live.
_Avoid_: Theme colour, highlight colour, primary colour

**Text colour**:
The Appearance setting that chooses the launcher text colour: automatic, white or black. Automatic picks the legible option for the current wallpaper, and White or Black override it on Home, the App List and Search. It applies live and defaults to automatic.
_Avoid_: Font colour, text tint

**Text size**:
The Appearance setting that scales Rail's text from 85% to 130% of the system font size. It defaults to 100%, composes with the system font size, and applies live.
_Avoid_: Font size, font scale, text scale

**Icon size**:
The Appearance setting that chooses how large a Launchable's icon draws: small, default, large or extra large. It scales the icons, row heights and label spacing on Home, in the App List and Search, and in launcher action rows, the Private Space row and its glyph, and sheet titles. Settings lists and the rename preview keep the default Icon size; it defaults to the default size, applies live, and Reset appearance restores it.
_Avoid_: App icon size, icon scale, icon dimensions

**Hide status bar**:
The Appearance setting that hides the status bar on Home and the App List, while Search, a Pop-up, a sheet, a picker and Rail Settings keep it. Swiping down from the top edge reveals it briefly through the system transient bars, holding a scroll shows it for two seconds (ADR 0008), and Swipe down still expands the notification shade. It is off by default and Reset appearance turns it off.
_Avoid_: Immersive mode, fullscreen

**Dim wallpaper**:
The Appearance setting that draws a Wallpaper scrim behind the App List and Search, so lists stay readable on busy wallpapers. The scrim fades with the existing App List and Search transitions. Home does not draw it and keeps its text outline. Settings, Pop-ups and sheets leave it out, except the Dim wallpaper preview in Settings, which draws it over the real wallpaper.
_Avoid_: Wallpaper tint, wallpaper dimming, dim overlay

**Dim level**:
The strength of the Wallpaper scrim Dim wallpaper draws, a percentage from 0% (none) to 60% (strong). It is stored in Room, defaults to none, applies live, and Reset appearance restores none.
_Avoid_: Dim strength, tint opacity

**Wallpaper scrim**:
The black layer Dim wallpaper draws at the Dim level's alpha, between Home and the App List and Search rows. Automatic launcher text and the system bar icons follow the dimmed wallpaper's contrast while it is drawn.
_Avoid_: Dim overlay, wallpaper tint

**Font**:
The Appearance setting that chooses the typeface Rail draws its text in: the system font, a Bundled font, or an Imported font. It defaults to the system font and applies live.
_Avoid_: Typeface, font family (when meaning the setting)

**Font id**:
The stored identifier of a Font: `SYSTEM` for the system font, a Bundled font's id, or an Imported font's generated id. Bundled ids are named beside `FontId.SYSTEM` in `core:data` and mapped to their font resources in `core:ui`.
_Avoid_: Font name, font key

**Font choices**:
The fonts the Font setting offers: the system font, every Bundled font and every Imported font.
_Avoid_: Font list, font menu

**Bundled font**:
A font Rail ships in `core:ui` under the SIL Open Font License 1.1, chosen by its Font id and listed with its copyright holder and licence on the Licences screen.
_Avoid_: Built-in font, packaged font, installed font

**Imported font**:
A .ttf or .otf font file the user imports with the Import font file row or receives in a Theme file. Rail stores it in its private fonts directory under a generated Font id, lists it in the Font choices by name, and deletes its file when the user removes it. Removing the chosen Imported font returns the Font to the system font, and an Imported font whose file no longer loads draws in the system font. Imported fonts are excluded from Android backup, so after an Android backup restore the stored Font id falls back to the system font with the load-failure message until the user imports the font again; a Backup file carries them.
_Avoid_: Custom font, user font, downloaded font

**Two-font mode**:
The Appearance setting that draws the Header and group marks in a Decorative font while every other Rail surface keeps the main Font. It is off by default; while it is on, an unset Decorative font follows the main Font, and Reset appearance turns it off.
_Avoid_: Dual font, header font

**Chosen font**:
The Font id one font slot, the main Font or the Decorative font, stores, as the Settings screen shows it. While it names an Imported font Rail can no longer draw, it shows the system font and is marked unavailable.
_Avoid_: Selected font, current font

**Decorative font**:
The font Two-font mode draws the Header and group marks in, chosen from the same Font choices as the main Font. It is unset until the user picks one, so it follows the main Font; Reset appearance and removing the Imported font it names return it to unset. An Imported font whose file no longer loads draws in the system font with the Font-unavailable message under its row.
_Avoid_: Display font, heading font, accent font

**Licences screen**:
The Rail Settings screen listing every Bundled font with its copyright holder and the full SIL Open Font License 1.1 text it ships under.
_Avoid_: Licenses screen, credits screen

**Accent colour palette**:
The named colours the Accent colour dialog offers alongside Material You and the hex field.
_Avoid_: Swatches, colour grid

**Material You**:
The wallpaper-derived colour scheme Rail uses while the Accent colour is Material You, which follows the wallpaper in both light and dark modes.
_Avoid_: Dynamic colour, Monet

**Reset appearance**:
The Appearance settings action that restores the Theme mode, Accent colour, Text colour, Text size, Font, Two-font mode, Decorative font, Icon size, Hide status bar and Dim wallpaper to their defaults, while keeping the Icon pack, Icon shape, Reshape old icons, Icon style, Dot colour, Auto-fill, Custom icons, names, Imported fonts and every other setting on the Appearance screen.
_Avoid_: Reset theme, restore look

**Theme**:
A named look the user saves on the Themes screen, stored in a Room table behind `IThemeRepository`; a Ready-made theme is read-only and not a saved Theme. It owns the Appearance settings, the Icon pack by package name, Icon shape, Reshape old icons, Icon style, Dot colour, Auto-fill, the clock style and the Header layout options (Clock and Date visibility, time and date formats, Show AM/PM, Alignment, Size and Battery visibility), and never holds Tap actions, Favorites, Folders, widgets or Custom icons. Applying a Theme writes its snapshot in one transaction and can be undone from a Snackbar; an Icon pack that is not installed applies with the System pack, a Font that cannot be drawn applies with the system font, and a Material You Theme stores no fixed Accent colour, so it follows wallpaper changes. Renaming a Theme changes only its name and refuses a blank name; Duplicate saves an independent copy of its snapshot under a name different from every saved Theme; deleting a Theme removes only that saved Theme and never changes the live look, even for the Current theme.
_Avoid_: Theme file (when meaning a Theme), skin, preset

**Theme wallpaper**:
An image a saved Theme can carry, stored in Rail's private wallpaper storage and shown behind the Theme preview with the Theme's Dim level and Text colour; the editor picks, replaces or removes it through the system photo picker. It is not part of the Theme snapshot or Current matching, Undo never restores it, a `.rlt` file can carry it, a Backup file carries each saved Theme's referenced wallpapers, and Android backup excludes it. See ADR 0010 and ADR 0009.
_Avoid_: Theme background, wallpaper setting

**Ready-made theme**:
A read-only Theme Rail ships in the app as a bundled manifest at `assets/ready_made_themes/<id>.json` in the shared Theme snapshot format, with its name in the string `ready_made_theme_<id>`; adding one needs only that manifest and name string. A bundled manifest is read strictly: version 1, the exact keys `ThemeSnapshot.toJson()` writes, valid enum values and values that round-trip unchanged, only bundled fonts or the system font and no Icon pack. A broken manifest is logged with Timber and skipped. Applying one applies its snapshot with the same Icon pack and Font fallbacks and Undo Snackbar as a saved Theme. Its actions offer only Edit, never Rename, Delete or Duplicate: Edit saves a duplicate in My themes under the same unique duplicate naming and opens the Theme editor on that new saved Theme, leaving the ready-made Theme unchanged.
_Avoid_: Preset theme, built-in theme, theme pack

**Ready-made themes**:
The Themes screen's section listing the Ready-made themes under its own heading, separate from My themes. Tapping a ready-made Theme shows its Theme preview with Apply.
_Avoid_: Theme gallery, theme store, presets

**Theme snapshot**:
The versioned JSON object a Theme stores and that `.rlt` files and ready-made themes reuse: every setting a Theme owns, with no fixed Accent colour for Material You. Reading a snapshot ignores unknown fields and gives missing fields their defaults: a missing `version` reads as version 1, and a newer version is read leniently the same way, so newer files import into older Rail; `.rlt` validation decides which versions it accepts. Bundled ready-made manifests are checked strictly against the shape `toJson()` writes while stored Themes and `.rlt` files keep the lenient read.
_Avoid_: Theme data, theme payload

**Theme file**:
The timestamped `.rlt` file a saved Theme is exported, shared or imported as: a zip whose first entry is `manifest.json` (format version, creation time, the Theme's name, its Theme snapshot JSON, its `assets/fonts/` references and its optional `wallpaper` reference) followed by `assets/`, `assets/fonts/`, its Imported font entries and its optional Theme wallpaper entry. Files it leaves out are named in the Manifest. It holds no Favorites, Custom icons, Tap actions, Folders, widgets or live look, is shared with the `application/zip` MIME type, and its Downloads entry uses the `application/octet-stream` MIME type and a fixed `rail-theme-yyyy-MM-dd-HHmmss.rlt` name. See ADR 0010.
_Avoid_: Theme archive, `.rlt` backup

**Theme import**:
The Themes action that picks a `.rlt` file with the system document picker, or a `.rlt` another App opens or shares with Rail, and opens its Theme import preview before storing anything; importing stores the Theme in My themes, its contained fonts as Imported fonts and its wallpaper as a Theme wallpaper, naming a missing Icon pack and missing fonts in the preview. See ADR 0010.
_Avoid_: Theme restore, theme upload, theme install

**Theme import preview**:
A validated `.rlt` file's Theme shown in the shared full-screen Theme preview dialog before it is stored, with its wallpaper drawn behind the mock Home, notices for a missing Icon pack, missing fonts and a wallpaper the file left out, and Add to My themes and Add and apply actions; Add and apply asks Home only or Both when the Theme has a wallpaper. Its unstored fonts and wallpaper draw from staging. See ADR 0010.
_Avoid_: Import dialog (alone), theme upload preview

**Current theme**:
The saved or ready-made Theme whose snapshot, after its Icon pack and Font fallbacks resolve, matches the live look. My themes marks matching saved Themes Current and pins them first; Ready-made themes marks a matching ready-made Theme Current too; no Theme is current when none matches.
_Avoid_: Active theme, applied theme

**Theme preview**:
A Theme, a Theme editor draft or a Theme import preview, shown on a mock Home before applying it or saving it: a mock status bar unless the Theme hides it, its Theme wallpaper behind Home with the Theme's Dim level and Text colour, Home's Header and a few sample Launchables drawn with Home's own composables under an `AppTheme` scoped to the Theme's snapshot, with its Icon pack and Font fallbacks resolved as applying resolves them. Its sample Launchables are installed personal Apps when any are eligible, or built-in sample Launchables otherwise, resolved through the same icon settings. It shows sample Launchables instead of live Favorites, notifications, calendar, media or battery data; it waits for the Apps to load while keeping the same blank, theme-independent surface and described semantics node, is never interactive, TalkBack hears it as one described element, and an Apply action stays separately reachable. Opening a Theme from My themes shows its Theme preview; leaving without applying changes nothing. A Theme import preview adds its notices and Add actions. The Theme editor keeps its draft's Theme preview visible above the controls and updates it as the draft changes.
_Avoid_: Theme thumbnail, mockup, theme card preview

**My themes**:
The Themes screen's list of the user's saved Themes, including imported Themes, with the Current theme pinned first; opening one shows its Theme preview, and Save to file, Share, Rename, Duplicate and Delete are offered on each.
_Avoid_: Saved themes list, theme library

**Themes screen**:
The Rail Settings screen holding Create theme, Save current look, the Kept Theme draft's Resume and Discard, My themes with its Theme preview, theme actions sheet, rename dialog, delete confirmation, Theme file status messages and a message when a Theme action fails, Ready-made themes with its Theme preview and Edit-only theme actions sheet, the Import theme row opening the Theme import preview, and the Undo Snackbar after applying a Theme. Each saved Theme's actions open the Theme editor, save or share a Theme file, rename, duplicate or delete it, while a ready-made Theme's Edit saves a duplicate and opens the Theme editor on it.
_Avoid_: Theme settings, Theme Studio (when meaning the editor)

**Kept Theme draft**:
The one unsaved Theme editor draft Rail holds after the editor closed without a save or Discard, such as on a Home press. The Themes screen offers Resume and Discard for it, and opening the editor on the same Theme, or on a new Theme for a new Theme's draft, resumes it with its unsaved changes. A newer one replaces it, and deleting the Theme it edits drops it. It is held in memory only, never on disk, so it is lost when Rail's process ends, including the restart after a Restore.
_Avoid_: Autosave, saved draft, recovered theme

**Theme editor**:
The Rail Settings screen that creates a Theme or edits a saved Theme against a live Theme preview. It works on a draft Theme snapshot with the same Appearance, Icon and Header controls as Settings plus the Theme wallpaper picker, importing a font but never removing an Imported font, starting a new Theme from the current look and an edited one from its saved snapshot; saving a new Theme asks for a name, saving an edit updates that Theme's row keeping its id, and neither ever writes the live settings. Leaving with unsaved changes asks before discarding, while an unchanged draft asks nothing, and the draft survives configuration changes and process death. A Home press or Search entry closes the editor at once without asking and leaves its unsaved changes as the Kept Theme draft.
_Avoid_: Theme Studio, theme designer, live editor

**Rotate Home**:
The Appearance settings switch that lets Rail follow the system's rotation. When unset, it is off below a smallest screen width of 600dp and on at 600dp or more. On Android 16 and later at 600dp or more, Android always rotates large screens, so Rail shows the switch on and disabled with an explanation.

**Home role**:
Android's system role for the app that handles the Home button. Rail requests it through the system Home role dialog.

**Default launcher prompt**:
The dismissible panel Home shows while Rail does not hold the Home role. It can be dismissed for the current process or turned off until the user enables it again in Advanced settings.

**Onboarding**:
The skippable first-run flow that introduces the Rail, Favorites, Search, Pop-ups and the Widget Area, offers optional notification access, calendar and contacts grants, and ends with the Home role request before Home. Rail stores its completion so it does not return after a skip, finish or restore, and Rail Settings can replay it.
_Avoid_: Setup wizard, intro flow

**Home suggestions**:
The Launchables Home shows below the Favorites that the user opens often and recently but has not made Favorites (at least three launches and a Recent use score of at least 1.0, so an App not opened for two to three weeks drops off), drawn quieter and announced as suggested. Folders are never suggested, whatever their Launch count and Recent use score. They are chosen when the launcher starts or stops and on leaving Home, never while Home is shown, and Edit Favorites leaves them out.
_Avoid_: Suggested apps, predictions, Search suggestions (which are another list)

**Stopped suggestion**:
A Launchable key the user chose Stop suggesting for in a Home suggestion's long-press menu. Home suggestions never show it again until the user resets the stopped suggestions, and the whole-database backup keeps it.
_Avoid_: Blocked suggestion, dismissed suggestion

**Suggest often-used Apps**:
The Rail Settings switch that shows or hides Home suggestions. It defaults to on; while it is off, Home shows only its Favorites.
_Avoid_: Suggestions toggle, predictions setting

**Home Apps**:
The Apps Home resolves its Favorites and builds the App List groups from: the Last-known App list until the live LauncherApps load finishes, then the live Apps. A Last-known Home Apps state builds the App List groups too, and the Rail, App List and Search show them at Last-known App List readiness, but its picker groups stay empty; stale-key cleanup, App Widget reconciliation and every consumer that needs exactly the installed Apps wait for live Apps and App List readiness.
_Avoid_: Saved Apps, cached Apps

**Home readiness**:
The Launchable readiness stage reached when Apps have loaded, either from the Last-known App list before the live LauncherApps load finishes or from that live load itself, so Home resolves its Favorites with Launchable customizations, Folder membership and Private Space rules. A Last-known state also builds its App List groups and shows them at Last-known App List readiness; with live Apps, it is seen only while the Launch counts that order those groups are still loading.
_Avoid_: Home loaded, Favorites loaded (when meaning readiness)

**Last-known Home readiness**:
Home readiness reached from the Last-known App list before the Launch counts that order its App List groups load. Home resolves Favorites, Folders and Pop-ups and the App List groups are built, but the Rail, App List and Search wait for Last-known App List readiness and the picker groups stay empty. A Locked Private Space container is listed; an Unlocked group waits for the live load. Stale-key cleanup and App Widget reconciliation wait for the live load and App List readiness.
_Avoid_: Saved readiness, cached Home

**Last-known App List readiness**:
The Launchable readiness stage reached when the Launchable State resolved from the Last-known App list and the Launch counts have loaded, so the groups built from that list are complete and ordered. The Rail shows every mark and the App List and Search may show those groups; a Locked Private Space container is listed and an Unlocked one waits for the live load, while the picker groups stay empty. The live load moves the state straight to App List readiness, where the live groups replace these.
_Avoid_: Cached App List readiness, Last-known ready (alone)

**App List readiness**:
The Launchable readiness stage reached once the live LauncherApps load has resolved and the Launch counts that order the App List groups have loaded, so every live group is complete and ordered, and App List visibility is true. It follows Home readiness in the stage order, but Home readiness is seen only while those Launch counts are still loading, and a Last-known App List-ready state moves straight here. Consumers that need exactly the installed Apps still wait for this stage: Stale-key cleanup, App Widget reconciliation, the pickers, Pop-up target-loss detection and the reopen-after-add flow, the Shortcut pin coordinator, Header tap action displayability, the Hidden apps screen, Widget Settings loading and Home suggestions projection.
_Avoid_: Launchables loaded, App List loaded

**App List visibility**:
The Launchable readiness property (`canShowAppList`) stating whether the Rail items, the App List and Scrolling UI state and the Search UI state may show the App List groups; true at Last-known App List readiness and App List readiness. The Rail index lookup resolves against the same groups as the Rail items, so before this property is true a Rail touch reaches only the Star and every other Rail index is ignored.
_Avoid_: App List shown, Rail ready

**Home fully drawn**:
The point when Home has been drawn with its Header, Widget Area and Favorites loaded, and Rail has reported it through the activity's fully-drawn reporter; an empty Home counts.
_Avoid_: Home ready (when meaning drawn)

**Home icons drawn**:
The point when Home has drawn every Favorite icon it shows, or failed to draw one, so the startup benchmark can time Home icons apart from Home fully drawn; a Home with no visible Favorite icon reaches it as soon as it is shown.
_Avoid_: Icons loaded, icons ready

**Last-known App list**:
The installed App list Rail saves after each live App load in its own Room database outside the backed-up AppDatabase and Android backup, so Home can resolve Favorites before the live LauncherApps load finishes. It carries each App's component, Profile serial, label, badged label, flags and install and update times, never holds Private Space Apps, and every live change replaces it.
_Avoid_: App cache, saved App list, app snapshot

**Group key**:
The key an App List group forms by, from a Launchable's resolved name in the device locale: its first letter uppercased, then replaced by the canonical letter its locale collates it as, which keeps letters the locale treats as its own (Æ, Ø and Å in Danish and Norwegian; Å, Ä and Ö in Swedish and Finnish; Ñ in Spanish) and folds every other accented letter into its base letter (É into E, Ü into U, Ё into Е in Russian). Among the letters the locale collates as one, the canonical one is the letter the locale sorts first, drawn from A-Z, the letters the supported alphabets add (Æ, Ø, Å, Ä, Ö, Ñ, Œ) and the locale's own script, so Danish and Norwegian group Ä under Æ, Swedish and Finnish group it under Ä, and a ligature collated as no single letter, such as Œ, keys by itself. A first letter in a script the locale does not write, such as Cyrillic, Greek or CJK on an English phone, keys by the first letter of the Latin transliteration of the whole name, so a polyphonic Han word transliterates in context; a letter ICU cannot romanize keeps its native letter, as does a non-letter initial such as an emoji, which keys by its whole code point; a name in Han, Hangul, Hiragana or Katakana on a locale that writes it (Korean, Japanese, Chinese) keys by that locale's index bucket instead of its first letter (Korean: initial consonant; Japanese: kana row, hiragana and katakana merged; Chinese: pinyin initial A-Z), and a name the index only catches in its overflow bucket, such as Japanese kanji, keys under "#"; a Latin name on a locale that writes another script keeps its Latin letter, ordered among the locale's own groups. Digit-prefixed and empty names share the "#" key, which stays first.
_Avoid_: First character, initial letter

**Initial group**:
The App List group and Rail mark for one Group key, ordered after the Star and before the Builtin group: "#" first, then, where the locale has an index, its index letters in index order, then the rest in the locale's collation order.
_Avoid_: Letter group, alphabet group

**App List**:
The launcher state showing every Launchable grouped by Group key in the device locale's order, then the Private Space group last, leaving out Hidden apps. While Show Recently installed is on, the list ends with the Recently installed section. The App List order setting chooses the order inside each group. Folders appear in the group for their resolved name, and the Apps they hold are left out until they leave the Folder. Private Apps appear only in the Private Space group.
_Avoid_: Drawer, all-apps, launcher list

**App List order**:
The setting choosing how the App List orders the Launchables inside each group: Alphabetical, Most used or Recently used. It defaults to Recently used.
_Avoid_: Sort order, app order

**Rank Folders by use**:
The setting choosing whether the App List ranks Folders by use alongside the other Launchables, or keeps them last in their group in their current relative order. It applies only to Most used and Recently used, and defaults to on.
_Avoid_: Folder sort, folder ranking

**Recently installed**:
The App List section after the Private Space group that lists the Apps first installed in the last 3 days, newest first, and an App leaves it once it is older than 3 days. Its Apps also stay in their Initial groups; it is not a group of its own, so it has no Rail mark, and scrolling to the end of the App List reaches it. Hidden apps and the private Apps of a Locked Private Space are left out.
_Avoid_: New apps, recent installs

**Show Recently installed**:
The Rail Settings switch that shows or hides the Recently installed section. It defaults to off.
_Avoid_: Recently installed toggle, new apps setting

**Launch count**:
The all-time number of launches Rail recorded for a Launchable or Shortcut key, or Pop-up opens for a Folder key.
_Avoid_: Usage count, launch tally

**Recent use score**:
A launch score that decays exponentially, so a recent launch, or a Folder Pop-up open, weighs more than an older one.
_Avoid_: Recency score, usage score

**Search**:
The launcher state for typing a query, which shows the matching Launchables and Shortcuts as Search results, followed by every other Search result such as the Calculator row.
_Avoid_: Search mode, finder

**Search entry**:
The exported `rail-launcher://search` intent other apps call to open Search.
_Avoid_: Search link, exported entry, search deeplink

**Search options sheet**:
The bottom sheet at the trailing end of the Search field that toggles the Search preferences used most while searching and opens the Search settings screen.
_Avoid_: Search quick settings, search menu

**Search settings screen**:
The Rail Settings screen holding every Search preference.
_Avoid_: Search section, Search screen

**Typed character**:
A printable character typed with a hardware keyboard while the launcher is shown, which opens Search with that character as the query.
_Avoid_: Key press, keystroke

**Keyboard shortcut**:
A key combination or unmodified Tab that fires a Launcher signal on Home or in the App List, such as Ctrl/Meta+F for Search or Ctrl+/ for the Keyboard shortcuts help sheet. Rail lists Keyboard shortcuts together with Typed character, Back and Row focus inputs as Keyboard help entries; any other Ctrl, Alt or Meta combination passes through, Tab passes through outside Home and the App List, and a Keyboard shortcut passes through while a text field has focus.
_Avoid_: Hotkey, key binding, Launcher shortcut

**Keyboard help entry**:
One input listed in the Keyboard shortcuts help sheet and the system keyboard shortcuts helper: either a Keyboard shortcut, an unmodified key that starts Search with a Typed character, Back, or a Row focus key. One ordered list feeds both surfaces.
_Avoid_: Help shortcut, listed shortcut

**Keyboard shortcuts help sheet**:
The bottom sheet Ctrl+/ opens in the launcher, listing every Keyboard help entry from the same ordered list as the system keyboard shortcuts helper. Back or Esc dismisses it.
_Avoid_: Shortcut menu, hotkey list

**Row focus**:
The hardware keyboard's focus on a Launcher row on Home or in the App List, which the arrow keys move and Enter opens as a tap would. The focused row paints the Focus indicator and moves TalkBack's accessibility focus to itself, so keyboard focus and TalkBack focus stay on one row. Row focus is not text-field focus, so Keyboard shortcuts and Typed characters still fire while a row has focus, and a modified key passes through.
_Avoid_: Cursor, selection, highlight

**Focus indicator**:
The themed background and ring painted around a keyboard-focused control. Launcher rows paint it for Row focus; controls outside Row focus, such as the Keyboard shortcuts help sheet title and Media Player buttons, paint it without moving Row focus. A hovered row never stacks its Row hover background under the Focus indicator.
_Avoid_: Focus ring (when meaning the background and ring), selection highlight

**Row hover**:
The tinted background a Launcher row paints while a mouse hovers it, removed when the pointer leaves. A row that also has Row focus paints the Focus indicator only, so the two states never stack.
_Avoid_: Hover highlight, mouse-over

**Secondary click**:
A press of the mouse's secondary button or of a stylus button on a Launcher row, which opens the row's long-press menu instead of tapping it, and never fires for a press an ancestor already consumed or for a drag that entered the row. Touch input has no secondary click, so tap and long-press behave as before.
_Avoid_: Right-click, stylus press

**Launcher signal**:
A one-shot request the launcher UI acts on: a HOME intent, a Search entry, a Keyboard shortcut or a Typed character the launcher activity hands it, or the Agenda the launcher UI opens on its own.
_Avoid_: Home event, intent event

**Home press**:
A HOME intent that arrives while Rail is already resumed and showing Home. The Home-press entry in Rail Settings opens Search on such a press instead of staying on Home.
_Avoid_: Home tap, re-selection

**Swipe up**:
An upward drag on Home past the end of its lists. The swipe-up entry in Rail Settings opens Search on it. A swipe up that starts on the Floating button runs its Swipe-up action and never triggers this Home swipe up or scrolls the list behind it.
_Avoid_: Upward swipe, flick

**Swipe-up action**:
The action the Floating button runs on a swipe up, off by default. It offers the same fixed choices and Launchables as its Tap action, including the Shortcut picker, through the same picker and dispatch, and its own picker adds None to clear it; swiping up when it is unset does nothing and plays no haptic. When its target is gone, unresolved or a Kept key held by a Locked Profile, swiping up opens the button's settings without naming a private App; once Stale-key cleanup clears a gone action, no Swipe-up action remains, so swiping up does nothing. A swipe up that starts on the button never triggers Home's Swipe up or scrolls the list behind it, plays the shared swipe threshold haptic, runs once and never counts as a tap or long press. It is stored beside the Tap action, included in Shortcut pins, Restore Shortcut placeholder marks and Stale-key cleanup, and named in Rail Settings beside the Tap action row only while the button is on. TalkBack offers it by name as an accessibility action beside the button's settings action only when one is set.
_Avoid_: Second action, swipe gesture

**Swipe down**:
A downward drag on Home past the start of its lists. The swipe-down entry in Rail Settings expands the notification shade on it.
_Avoid_: Pull down, downward swipe

**Search result**:
One row of Search results: a Launchable or Shortcut match, or a row Search adds such as the Calculator row.
_Avoid_: Match, hit

**Calculator row**:
The Search result that shows an arithmetic expression and its result, with `%` as modulo, and copies the result to the clipboard when tapped or opened with Go. It always follows the Launchable and Shortcut results and is the Top result only when none match.
_Avoid_: Calculator result, calculator widget

**Search engine**:
The web engine the Web search row uses: None, Google, DuckDuckGo, Brave, Kagi, Startpage, Bing or Perplexity, or a custom `http` or `https` URL template containing `%s` where the encoded query goes. The Search engine picker offers None at any time; choosing it stores no engine and turns Live web suggestions off. With none, Search shows no Web search row and no Web suggestions. Google, DuckDuckGo, Brave, Kagi and Bing also offer Web suggestions; Startpage, Perplexity, a custom template and None offer none.
_Avoid_: Search provider, web engine

**Typed URL**:
A query that looks like a web address, which Search offers to open directly in the default browser instead of searching for it.
_Avoid_: Entered URL, guessed URL

**Typed URL row**:
The Search result that opens a Typed URL in the default browser. It follows the Calculator row and precedes the Web search and Play Store rows.
_Avoid_: URL result, link row

**Web search row**:
The Search result that opens the query as a web search with the Search engine. It follows the Typed URL row and precedes the Play Store row.
_Avoid_: Web result, search row

**Live web suggestions**:
The Search setting that fetches Web suggestions from the Search engine while the user types. It is off by default; while it is off, Search never contacts the Search engine.
_Avoid_: Autocomplete, autosuggest, web result setting

**Web suggestion**:
A query the Search engine suggests for what the user has typed, fetched only from the selected engine while Live web suggestions is on. Search asks for none while the query shows its Calculator row or Typed URL row.
_Avoid_: Autocomplete entry, autosuggest, prediction

**Web suggestion row**:
The Search result that opens the Web search for a Web suggestion with the Search engine. It follows every other Search result, including the Play Store row.
_Avoid_: Autocomplete row, suggestion result, web result

**Play Store row**:
The Search result that opens a Play Store search for the query, falling back to the Play Store web address when no Play Store app accepts it. It follows the Web search row, is off by default and is never the Top result.
_Avoid_: Store row, app store row

**Publisher name**:
The name of the App that publishes a Shortcut, shown under that Shortcut in Search so Shortcuts with the same name are distinguishable.
_Avoid_: Owner name, app label

**Shortcut search source**:
The source Search reads the Shortcuts of every Package representative from, with their Publisher names and whether they are Hidden.
_Avoid_: Shortcut picker, shortcut provider

**Contact search source**:
The source Search reads matching contacts of the current profile from while Contact results is on and the Contacts permission is granted.
_Avoid_: Contacts provider, contact picker

**Contact row**:
The Search result for a matching contact of the current profile, with call and message buttons that open the dialer and the messaging app; a contact without a number has neither button. Only the current profile's contacts are searched.
_Avoid_: Person row, contact result

**Top result**:
The first Search result other than a Contact row, a Web suggestion row or the Play Store row, which the IME Go action opens; when it is the Calculator row, Go copies its result instead.
_Avoid_: First result, primary result

**Auto-launch**:
The Search setting that opens the only Launchable or Shortcut result without pressing Enter, and only when the new query is longer than the previous one and starts with it, so deleting text or replacing it with something that does not extend it never fires it. It does not fire when that result is Paused, Disabled or a Folder, which opens its Pop-up instead, or when a Calculator or Contact row is also showing.
_Avoid_: Auto-open, auto-start

**Bottom-anchored results**:
The Search setting that reverses the Search results, leaving the query field at the top so the Top result sits next to the keyboard.
_Avoid_: Bottom search, reversed results

**Search suggestions**:
The rows Search shows before typing: recently installed Apps, the last Launchable opened from Search within 15 minutes, and the Launchables opened most often from Search. They can be turned off in Rail Settings and removed one at a time.
_Avoid_: Recents, predictions, quick access

**Search history**:
The launches Rail records from Search, each with its launch count, last-launched time and whether the user removed it from Search suggestions.
_Avoid_: Usage log, search log

**Search projection**:
The Search history, clock reading, Shortcuts, contacts and Web suggestions the Search rows and Search suggestions are built from. Its sources are read only while Search is open, and stop after the shared timeout once it closes, so Home and the App List never read them; a session that starts after that timeout starts unloaded.
_Avoid_: Search data, Search cache

**Group mark**:
What a group shows on the Rail and above its App List section: its text label or, for Private Space, a shield.
_Avoid_: Glyph, icon (when meaning a mark)

**Rail**:
The index of marks along the screen edge used to jump through the App List; touching it or any Scrub edge from Home opens the App List. Its marks are the Star, which stands for Home, the Initial groups, the Builtin group and, when a Private Space exists, its shield last. While Show Rail is off it draws no marks, and its Scrub edges still scrub the App List.
_Avoid_: Scroll bar, alphabet, wave

**Last touched Rail index**:
The Rail index stored when the Rail is scrubbed or released on a group, and the first group's Rail index when the App List toggle opens the App List. The selected group is re-resolved by its Group key whenever the Launchables change; if that Group key disappears, the selection moves to the group now at the Last touched Rail index, clamped to the Rail, and releasing the Rail opens the App List at that group.
_Avoid_: Finger index, preview index

**Rail side**:
The screen side, relative to the layout direction, where the Rail is drawn: the layout start or the layout end. It defaults to the layout end.
_Avoid_: Rail position, rail alignment

**Rail haptics**:
The Rail Settings switch that turns the tick haptics the Rail plays while scrubbing on or off. It defaults to on; while it is off, scrubbing the Rail or a Scrub edge stays silent and the launcher's other haptics are unchanged.
_Avoid_: Haptic feedback toggle, scrub vibration

**Show Rail**:
The Rail Settings switch that draws the Rail's marks. It defaults to on; while it is off, the App List draws no Rail, and every enabled Scrub edge still scrubs it, including the edge where the Rail would be drawn.
_Avoid_: Show alphabet, Rail visibility

**Scrub edges**:
The screen edges, relative to the layout direction, whose touches scrub the Rail: the layout start, the layout end, or both.
_Avoid_: Scroll edges, touch edges, Rail edges

**Rail scrub strip**:
The invisible touch strip on a Scrub edge that scrubs the Rail as if the finger were at the same height and the same distance in from the Rail's own edge. Every enabled Scrub edge without a drawn Rail has one, and while Show Rail is off both do, so the edge where the Rail would be drawn still scrubs.
_Avoid_: Rail mirror strip, ghost Rail, invisible Rail, edge strip

**Rail wheel step**:
The move one mouse wheel notch over the Rail makes: one mark per notch, toward the last mark on a downward notch and the first on an upward one, stopping at the first and last mark. A hovering pointer never steps the Rail.
_Avoid_: Wheel scroll, Rail scroll

**Double-tap to sleep**:
The Gestures setting that locks the screen when the user double-taps the Rail, a Rail scrub strip or an empty area of Home, the App List or Search. It is off by default and only works while it is Armed; while the setting is on without Rail's screen-lock service, the setting shows that it needs setup.
_Avoid_: Quick lock, double-tap to lock

**Armed**:
Double-tap to sleep's state of being able to lock: its setting is on, Rail's screen-lock service is enabled and no screen reader's touch exploration takes the gesture. The Rail and each Rail scrub strip pair taps only while it is Armed.
_Avoid_: Enabled (when meaning Armed), active

**Empty area**:
The part of a launcher surface where no row, Widget or other interactive item takes the touch. A long press on Home's empty area opens its menu, and a double tap locks the screen while Double-tap to sleep is Armed.
_Avoid_: Blank space, background

**Rail tap**:
A touch on the drawn Rail or a Rail scrub strip that presses and releases on the same mark without becoming a scrub or being held for the system's long-press timeout. Two Rail taps on the drawn Rail, or two on the same Rail scrub strip, that land on the same mark within the system's double-tap timeout are a double tap, which locks the screen only while Double-tap to sleep is Armed; a touch that becomes a scrub never completes one, and the drawn Rail and each Rail scrub strip pair only their own taps.
_Avoid_: Click, press, single tap

**Screen-lock service**:
Rail's minimal accessibility service. It receives no accessibility events and reads no window content: it only locks the screen when Double-tap to sleep asks, and its description is the disclosure shown before the user enables it.
_Avoid_: Quick lock service, sleep service

**Widget**:
A self-contained panel shown on Home, either built into Rail (the Header, the Media Player) or an App Widget.
_Avoid_: Card, glance

**App Widget**:
An Android app widget, provided by another app and hosted by Rail.
_Avoid_: Custom widget, third-party widget

**Header**:
The built-in clock-and-date Widget, present in the Widget Area by default.
_Avoid_: Glance, clock bar

**Weekday clock style**:
The Header style that shows the weekday prominently above the time and date. Its system-default Tap action opens the alarm list for both the time and the date.
_Avoid_: Day clock

**Tap action**:
What tapping a tappable launcher target opens: one of its fixed choices or a chosen Launchable. Each tappable target chooses which fixed choices and Launchables its picker offers. The Header's fixed choices are the system default, the Agenda and nothing, its offered Launchables exclude Folders, and a removed Launchable or an action it does not offer falls back to the system default. The Floating button's Tap and Swipe-up actions share the fixed choices Open Search, Open App List and the Agenda and the offered Launchables Apps, Standalone shortcuts and Folders; their picker alone opens the Shortcut picker for any App's Shortcut, and only the Swipe-up action's picker adds None to clear it. A Folder opens its Pop-up above the button for either action, and a removed Launchable leaves the Tap action as a placeholder while it makes the Swipe-up action open the button's settings.
_Avoid_: Shortcut, click action, gesture

**Agenda**:
The bottom sheet listing the upcoming events the Event settings select, grouped by local day: Today, Tomorrow, then dates. A Header or Floating button Tap or Swipe-up action or a Keyboard shortcut opens it through a Launcher signal; tapping an event opens it in the calendar App.
_Avoid_: Calendar sheet, schedule, event list

**Media Player**:
The built-in Widget that appears on Home while an app is playing media and shows its playback controls.
_Avoid_: Media card, music widget, now playing

**Excluded apps**:
Apps whose media sessions never trigger the Media Player. Exclusion is by package and stays stored even when the app is uninstalled.
_Avoid_: Ignored apps, blocked apps, media blacklist

**Widget Stack**:
Several Widgets sharing one place and one height in the Widget Area or a Pop-up, shown one at a time and switched by swiping sideways. Adding a Widget with **Add next to** places it in the same place as the Widget it was added from, as a new Stack page.
_Avoid_: Carousel, pager

**Stack page**:
One Widget inside a Widget Stack, selected by paging sideways.
_Avoid_: Stack item, tab

**Stack cap**:
The maximum number of pages a Widget Stack may hold, set in Rail Settings (2–8, default 4). One setting covers the Widget Area and Pop-ups.
_Avoid_: Stack limit, max pages

**Place**:
An ordered slot holding one Widget or Widget Stack: a place in the Widget Area, or the single widget place at the top of a Pop-up.
_Avoid_: Slot, row

**Edit Widgets draft**:
The in-memory order, stack membership and removals edited during Edit Widgets, committed atomically on Done.
_Avoid_: Edit state, pending layout

**Drag handle placement**:
Where a drag handle sits relative to the content it reorders: before it on the layout start or after it on the layout end, aligned to that same side and clear of the Rail's touch column.
_Avoid_: Handle position, handle side

**Resize mode**:
The Home edit mode that changes one Widget Area place's height.
_Avoid_: Resize screen, resize drag

**Widget Area**:
The region at the top of Home, above Favorites, holding an ordered column of Widgets and Widget Stacks.
_Avoid_: Widget page, widget list

**Pop-up widget**:
The App Widget or Widget Stack at the top of a Pop-up, owned by that Pop-up and kept out of the Widget Area, Edit Widgets and the Widgets settings list.
_Avoid_: Card widget, popup widget

**Move Widget Area**:
The Home edit mode that moves the Widget Area, and everything below it, down by a top offset.
_Avoid_: Move clock, shift widgets

**Top offset**:
How far down Home the Widget Area starts, from 0 to half of Home's safe height in 8dp steps.
_Avoid_: Widget padding, top margin

**Widget spacing**:
The gap between Widget Area places, chosen from None, Small, Default, Large and Extra large.
_Avoid_: Widget padding, place margin

**Backup file**:
The timestamped `.rlb` file a user creates from Rail Settings > Advanced: a Manifest, a `VACUUM INTO` copy of the `AppDatabase`, the Gallery Custom icons, the Imported fonts and the saved Themes' wallpapers, never the Last-known App list.
_Avoid_: Export, backup archive

**Backup preview**:
What Rail shows after the user picks a Backup file or another app opens or shares one with Rail, and before anything is restored: the Manifest's creation time, Rail version code and counts of Favorites, Folders, widgets and saved Themes, with a warning that restoring replaces the current setup.
_Avoid_: Restore details, backup info

**Share backup**:
The Advanced action that writes a Backup file to Downloads and opens the system share sheet for it, so the user can send it to another app. The sheet opens only while Settings is resumed; a request that arrives when it is not is dropped and leaves the Backup file in Downloads.
_Avoid_: Send backup, share archive

**Restore**:
Replacing Rail's setup with a Backup file's contents after the user confirms its Backup preview: the Backup file's database is migrated in a staged copy, its App Widget ids are dropped, onboarding is marked complete, and the live database, icons, fonts and Theme wallpapers are swapped in before Rail restarts.
_Avoid_: Import, backup import, load backup

**Announcement delay**:
The bounded wait before Rail restarts after a Restore result, so an accessibility service can announce it first. Android reports nothing when an announcement finishes, so Rail waits only while a service is enabled, for the timeout that service recommends, capped at a short upper bound, and restarts at once otherwise.
_Avoid_: TalkBack delay, restart timeout

**Rebind**:
Giving a restored App Widget a fresh App Widget id from this device and binding it to its stored provider, because the Backup file's ids are invalid here. A Widget whose provider requires configuration stays marked as needing configuration until the user runs its configuration activity, and one the system refuses to bind stays marked as needing binding until the user allows it.
_Avoid_: Recreate, re-add

**Needs binding**:
The state of a restored App Widget whose fresh id is allocated but not bound because the system has not granted Rail permission to bind it: it shows a placeholder whose tap opens the system bind consent, then configuration if the provider needs it.
_Avoid_: Unbound, permission needed

**Needs configuration**:
The state of a restored App Widget that was rebound but must still run its provider's configuration activity before it can render: it shows a placeholder and offers the existing Reconfigure action.
_Avoid_: Unconfigured, pending setup

**Manifest**:
The JSON that describes what a Backup file, a Theme file or a Ready-made theme holds. A Backup file and a Theme file each begin with theirs, the zip entry `manifest.json`: a Backup file's records its format version, Rail version code, `AppDatabase` schema version, creation time and counts of Favorites, Folders, widgets and saved Themes; a Theme file's records its format version, creation time, the Theme's name and Theme snapshot, and the fonts and wallpaper it carries or leaves out. A Ready-made theme's is the bundled asset holding only its Theme snapshot.
_Avoid_: Metadata, index
