# RIDER TRACKER - Quick user manual

For Android 10 or newer. The app records on your phone. There is no login, server account, automatic sync or automatic transfer to another phone. Rapido and Swiggy records are separate; this app does not read their apps or accept jobs for you.

## 1. Install or update

1. Get `app-debug.apk` directly from the person you trust who built it. Do not install a renamed or modified copy from an unknown sender.
2. Before updating, open the installed app and export a JSON backup using section 10 below.
3. Open the APK in your phone's file manager. If Android asks, temporarily allow that file manager to install unknown apps. Android settings names vary by phone.
4. Choose **Install**, or **Update** if the app is already installed. An update must use the same app identity and signing certificate to keep its records.
5. After installation, turn that file manager's **Allow from this source** / unknown-app installation permission OFF again. RIDER TRACKER does not need this permission to run.
6. Open **RIDER TRACKER**. If an update fails, keep the installed app and its data. Ask the builder for the matching APK; do not uninstall or clear storage as a quick fix.

This is a locally shared debug APK, not a Play Store release. No particular public download or APK release is promised by this manual.

## 2. Allow GPS and do a safe first test

1. Park safely. Turn on Android **Location**.
2. Start tracking from the visible app. If **Enable precise location** appears, tap **Continue**.
3. In Android's permission prompt, choose **Precise** location and **While using the app**. Approximate location is insufficient for this tracker. Allow notifications if offered so you can see tracking status.
4. Wait outdoors for the GPS status/accuracy message. Waiting, poor accuracy or disabled GPS can leave distance unchanged. Standing still should not create a growing distance total.
5. To check your phone before relying on it, use **Petrol** > **Start Tracking**. While parked, lock the screen or put the app in the background. Take a short, safe route without touching the phone while moving.
6. Park again, reopen the app and check distance and duration. Tap **Stop Tracking** and then **Confirm**. Check **Travel history**.

Background behavior varies with the phone and its battery settings; it is not guaranteed on every device. Do not force-stop the app during tracking. The app does not need mobile data or an always-allow background-location grant for its normal foreground-service tracking.

## 3. Find your way around

- Home: **Rapido**, **Swiggy**, **Petrol**, **Daily Earnings**.
- Dashboard modes: **Daily** and **Weekly**. Scroll to see all cards and charts.
- Tap the menu beside **RIDER TRACKER** for **Daily History**, **Weekly Report**, **Export / Backup**, **Settings**, or **Help**.
- Use **Home** in the header or Android Back to return. Android Back also closes the menu.
- Yellow identifies Rapido, orange Swiggy, teal Petrol and green Earnings. Read the labels too: green tracking status and red stop/error messages have their own meanings.

## 4. Rapido shifts and individual rides

1. Open **Rapido** and tap **Start Shift** while parked.
2. Watch the shift's distance, duration, **Started** time and **Status**.
3. For the first individual ride, tap **Start ride 1**. A ride can start only inside an active Rapido shift.
4. After finishing that ride and parking, tap **Stop ride 1** > **Confirm**. The next button becomes **Start ride 2**, and numbering continues.
5. At the end of work, tap **Stop Shift** > **Confirm**. If a ride is still active, the confirmation explains that both will be completed.
6. Check **Shift history** > **View details** for the saved shift, rides and summary. You can start another shift on the same day.

Only one ride can be active at once. The shift continues between and during rides. A 32 km shift containing a 5 km ride is still **32 km**, not 37 km. The summary separately shows individual ride distance and distance outside rides.

## 5. Swiggy shifts and orders

1. Finish any Rapido shift first. Open **Swiggy** > **Start Shift**.
2. When you accept an order, tap **Start order 1** while safely parked. Leave it running through restaurant pickup and delivery.
3. After delivery and parking, tap **Stop order 1** > **Confirm**.
4. Start the next numbered order when needed. Only one order can be active at once.
5. End work with **Stop Shift** > **Confirm**. An active order is completed with the shift after confirmation.
6. Open **Shift history** > **View details** to review saved orders.

Rapido and Swiggy shifts cannot run together. Their earnings and distances remain separate. Order distance is already included in Swiggy shift distance.

## 6. Petrol: personal travel and expenses

### Track travel

1. Open **Petrol** > **Start Tracking**.
2. Check live distance, duration, start time and status.
3. When done and parked, tap **Stop Tracking** > **Confirm**.
4. Review **Travel history** > **View details**.

This tracker works without a work shift and can also run alongside one. Its distance is shown separately and is never added to work distance.

### Save a petrol expense

1. Open **Petrol** > **Add petrol expense**.
2. Enter only **Amount (₹)**, greater than zero, with at most two decimal places.
3. Check the read-only **Date**: a new expense uses today's local phone date.
4. **Tracking Start** and **Tracking Stop** come from the latest completed Petrol Tracking session ending on that date. They are not the time you opened the expense form.
5. If no completed session exists, the form says so. You can still save a valid amount; it does not invent times.
6. Tap **Save**. Multiple expenses on the same day are allowed. Review **Today** and **This week** totals.

There are no litres, notes or manual date/time fields on this expense form. In **Expense & mileage history**, use **Edit** to change an amount, or **Delete** > **Confirm** to remove an entry. Editing keeps its saved date and any legacy details.

### Mileage is separate

1. Tap **Add mileage measurement**.
2. Enter distance and fuel actually consumed over the same interval, then **Save**. Buying petrol alone does not measure consumption.
3. For **Full tank to full tank**, fill fully at both ends. Enter odometer readings or measured interval distance. Include all refilled litres after the initial fill, including intermediate fills and the final refill; exclude the initial fill itself.

Mileage is distance divided by consumed litres. **Insufficient data** means there is no usable consumption measurement. It does not mean zero mileage.

## 7. Daily Earnings

1. Open **Daily Earnings**. Tap the date to choose a day, or use **Prev** / **Next**.
2. Enter **Swiggy Earnings (₹)** and **Rapido Earnings (₹)**. A blank platform field counts as zero. Negative amounts are not accepted.
3. Check **Total Earnings**, **Daily Petrol Expenses** and **Balance After Petrol**.
4. Tap **Save earnings**, or **Update earnings** for an existing date.
5. In **Earnings history**, tap **Edit**, change the amount and tap **Update earnings**. Saving the same date updates that date instead of adding a duplicate. **Delete** asks for **Confirm**.

Balance after petrol is earnings minus recorded petrol expenses. Other costs, such as servicing and insurance, are not deducted; this is not complete net profit.

## 8. Dashboards and weekly report

1. On Home, select **Daily** and choose a date. Today is selected initially.
2. Review platform distances/durations, completed rides/orders, earnings, petrol, balance, separate personal travel and measured mileage.
3. Choose **Weekly**, or open the menu > **Weekly Report**.
4. Use **Prev** / **Next** for earlier/later weeks, or tap the date. Weeks run Monday to Sunday.
5. Scroll for daily distance/earnings charts, Rapido-versus-Swiggy distance and earnings-versus-petrol comparisons. Averages use all seven days.

Charts use your local records. Travel crossing midnight is split between days; ride/order counts use completion day. Mileage uses measurements ending in the selected period. Zero/empty cards are normal before you save records.

## 9. History and deletion

- **Daily History** shows a selected day's overview and tracking records. Open the relevant module from Home to manage records.
- Module date filters accept `YYYY-MM-DD`; leave blank to see all saved sessions. Work/personal session history filters use the session's start date.
- **View details** shows start/end times and any child rides/orders; **Hide details** collapses them.
- **Delete session** > **Confirm** removes the shift and its rides/orders together. Complete an active/interrupted session before deleting it.
- Export a backup before deleting anything important. There is no undo button or server copy to recover deleted records.

## 10. JSON backup, restore and CSV

### Export a backup regularly

1. Open the menu > **Export / Backup** (the same controls are in **Settings**).
2. Tap **Export JSON backup**. Choose a local folder and save using Android's file picker.
3. Wait for **Backup exported**. Keep a private copy somewhere you control, preferably also outside the phone.

### Restore carefully

**Restore replaces all current app records. It does not merge two phones or combine backups. Export your current data first.**

1. Complete all active or interrupted sessions. Otherwise **Restore JSON backup** is disabled.
2. Tap **Restore JSON backup** and select a genuine Rider Tracker JSON backup, up to 20 MB.
3. Read **Replace local data?** and the record counts. Choose **Cancel** if unsure.
4. Tap **Confirm** only when you want the selected backup to replace current records. Invalid/unsupported files are rejected before replacement.
5. Check history and totals. Any restored unfinished sessions require recovery; missing GPS distance is not reconstructed.

### CSV reports

Tap **Export all records as CSV**, choose a location and save. CSV is for reviewing records in a spreadsheet; it cannot be imported as a Rider Tracker backup. Exported currency columns use paise and distance columns use metres. The file picker may offer cloud providers installed on the phone, but a local folder does not require cloud access.

## 11. If something goes wrong

| What you see | What to do |
| --- | --- |
| GPS disabled or waiting | Park, turn on Android Location, check precise permission and wait outdoors. Tap **Location settings** if shown. No GPS distance is invented. |
| Low accuracy or distance not growing | Wait for a better signal. Standing still, tiny movement and suspicious jumps may be filtered. Do not test by waving the phone indoors. |
| Permission denied | Use **Settings** > **App permissions & battery settings** to open Android settings. Allow precise location while using the app; enable notifications there if needed. |
| Tracking stops in the background | Check Android app/battery restrictions, then safely repeat the short test in section 2. Settings vary by phone. |
| **Tracking interrupted** | Reopen the app. **Resume saved sessions** resumes all saved unfinished sessions. To finish instead, open the module and use its Stop control and **Confirm**. The unobserved gap is excluded. |
| Start disabled / other shift message | Finish the other platform's shift, or resume/complete an interrupted session first. |
| Expense or earnings will not save | Use digits and at most two decimal places; no negative signs or currency symbol in the entered number. Expenses must exceed zero. |
| Restore fails | Keep the current data and original file. Check that it is a supported JSON backup, not CSV, and no sessions are open. Do not clear app storage to fix this. |

In **Settings**, **GPS update interval** offers **2s**, **3s**, **5s** and **10s**. A saved interval applies the next time GPS starts. Shorter intervals can use more battery.

## 12. Protect your records

- Use a phone screen lock. JSON/CSV exports are readable files and can contain your work times, distances, fuel expenses and earnings. The app does not password-protect those exports.
- Do not post backups, screenshots with personal records, or phone database files in public repositories or groups.
- Uninstalling, clearing app storage, losing the phone or resetting it can remove local data. Automatic cloud recovery is not provided. A JSON backup is your recovery copy.
- Before switching phones, export on the old phone, privately move the file, install the trusted APK on the new phone and restore there. The old and new phones will not stay synchronized.
- Use the menu's **Help** for a short offline reminder. Operate every tracking control only when safely parked.
