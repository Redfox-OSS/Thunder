# Writes the Play Store guide's HTML. Run guide.mjs afterwards to print it as a PDF.
import html, pathlib, sys
D = pathlib.Path(sys.argv[1]); T = {p.name[:2]: p.read_text().strip() for p in (D/"4 Text to paste").glob("*.txt")}
e = html.escape
def paste(k, name): return f'<div class="paste"><b>Paste from “4 Text to paste / {name}”</b><pre>{e(T[k])}</pre></div>'
def table(rows, a="What it asks", b="What to put"): return f"<table><tr><th>{a}</th><th>{b}</th></tr>" + "".join(f"<tr><td>{x}</td><td>{y}</td></tr>" for x, y in rows) + "</table>"
def steps(*s): return "<ol>" + "".join(f"<li>{x}</li>" for x in s) + "</ol>"
def note(t, kind="note"): return f'<div class="{kind}">{t}</div>'
def path(*p): return '<p class="path">Where: ' + " <i>›</i> ".join(p) + "</p>"
img = lambda f, a: f'<figure><img src="/store/{f}"><figcaption>{a}</figcaption></figure>'
S = []
def sec(t, *body): S.append((t, "".join(body)))

sec("Put the review video on YouTube",
 "<p>Google asks for a video of every background service. Yours is ready, but it must be a link, so do this first.</p>",
 steps("Open <b>studio.youtube.com</b> and choose Create, then Upload videos.",
  "Upload <b>3 Review video / thunder-background-monitoring.mp4</b> (49 seconds, no sound).",
  "Fill in the details below. Visibility must be <b>Unlisted</b>. Private won’t work, because Google’s reviewers couldn’t open it.",
  "Copy the video link and keep it for step 7."), paste("07", "07 youtube details for the review video.txt"))
sec("Create the app",
 path("Play Console home", "Create app"),
 table([("App name", "<b>Thunder: Battery Monitor</b>"), ("Package name", "<b>dev.redfox.thunder</b><br>This can never be changed. Check it letter by letter."),
  ("Default language", "English (United States) – en-US"), ("App or game", "App"), ("Free or paid", "Free"), ("Contact email", "hello@debayan.space"),
  ("Developer Program Policies", "Read and tick"), ("US export laws", "Read and tick"), ("Play App Signing terms", "Read and tick")], "Field"),
 note("If it says the package name needs registration or proof of ownership, that’s expected. Go to step 3. If it doesn’t, skip step 3."))
sec("Prove you own the name (if asked)",
 "<p>Thunder 1.0.0 is already on GitHub, so Android knows <b>dev.redfox.thunder</b>. Google may ask you to prove you hold the key that signed it. You did the same for Alarmzy.</p>",
 path("Android developer verification", "Package names", "dev.redfox.thunder", "Add key"),
 steps("Pick the key whose SHA-256 fingerprint is:<br><code>B3:B7:A3:E9:6C:72:05:7F:9B:33:A0:1B:E0:94:05:D7:<wbr>E9:E5:D6:A9:BE:1C:2A:A1:18:F9:C1:66:D6:93:54:F2</code>",
  "Play Console shows a short code. Compare it with the one in <b>5 Key ownership proof (if asked) / CHECK THIS CODE FIRST.txt</b>. Google ties the code to your developer account, so it should be the same one you got for Alarmzy.",
  "If it’s the same, upload <b>thunder-ownership-proof.apk</b> from that folder. It’s already signed.",
  "Wait for the email saying the name is registered. Then carry on."),
 "<h3>If the code is different</h3>",
 steps("Unzip <b>Thunder Signing Key.zip</b> from your Drive into Downloads, so you have a folder called <b>Thunder Signing</b>.",
  "Open Terminal. Type <b>bash</b> and a space, drag <b>make-ownership-apk.sh</b> into the window, then type the new code in quotes and press Return.",
  "Upload the new <b>thunder-ownership-proof.apk</b> from your Downloads folder.",
  "If it says Java isn’t installed, install Android Studio and try again."),
 note("The proof APK is only for this check. Don’t upload it as a release or share it."))
sec("Choose the signing key",
 "<p>Do this <b>before</b> your first release. Google signs the app that people download. By default it makes a new key, but Thunder on GitHub uses your own key, and Android refuses to update an app when the key is different.</p>",
 table([("<b>Use your own key</b><br>Recommended", "People who have Thunder from GitHub, including you, can update from Google Play and keep their history. It takes about ten minutes."),
  ("<b>Let Google make a key</b><br>Default, nothing to do", "Anyone with the GitHub version must uninstall it first, and their history is lost.")], "Option", "What it means"),
 "<h3>To use your own key</h3>", path("Your app", "Protected with Play", "Play Store protection", "Manage Play app signing", "Change key"),
 steps("Choose <b>Provide a copy of your app signing key by following the instructions</b>. The console gives you a tool (pepk.jar) and an encryption key file to download.",
  "Unzip <b>Thunder Signing Key.zip</b> from your Drive into Downloads. Put the two downloaded files in Downloads too.",
  "Open Terminal and run these two lines first. The second lets this Mac find Java:<pre class='cmd'>cd ~/Downloads\nexport PATH=\"/opt/homebrew/opt/openjdk@21/bin:$PATH\"</pre>",
  "Run the command Play Console shows. Use these values in it:" + table([("Keystore", "\"Thunder Signing/thunder-release.jks\"<br>Keep the quotes, because the folder name has a space."), ("Alias", "thunder"), ("Passwords", "In Thunder Signing / keystore.properties. Type them only in Terminal. Nothing shows while you type.")], "Value"),
  "Upload the zip file it creates.", "Check that the app signing certificate now shows the SHA-256 fingerprint from step 3, starting <b>B3:B7:A3</b>."),
 note("<b>Keep Thunder Signing Key.zip safe.</b> It has the key and its password. If you lose it, you can’t update the GitHub version. When you finish this step, delete the unzipped copy from Downloads.", "warn"))
sec("Fill in App content",
 path("Your app", "Monitor and improve", "Policy and programs", "App content"),
 "<p>Each of these is a separate form. Some appear only after you upload the bundle in step 7. If one isn’t there yet, come back to it.</p>",
 table([("Privacy policy", "<b>https://debayan.space/thunder/privacy-policy</b>"), ("Ads", "<b>No</b>, my app does not contain ads"),
  ("App access / sign-in details", "<b>All functionality is available without special access.</b> Thunder has no login."),
  ("Target audience and content", "Tick <b>13–15, 16–17 and 18 and over</b>. Don’t tick any age under 13, because that brings in Google’s Families rules.<br>If asked whether the store listing could appeal to children: <b>No</b>"),
  ("Advertising ID", "<b>No</b>, my app does not use an advertising ID"), ("Government apps", "<b>No</b>"), ("Financial features", "<b>My app doesn’t provide any financial features</b>"),
  ("Health apps", "<b>My app does not have any health features.</b> “Health” in Thunder means the battery’s health."), ("News apps", "<b>No</b>")], "Form", "Answer"),
 "<h3 class='pb'>Content rating</h3>",
 table([("Email address", "hello@debayan.space"), ("Category", "The one for all other app types: a utility, not a game or a social app"),
  ("Violence, sexual content, bad language, drugs, gambling", "<b>No</b> to all"), ("Can users interact, chat or share content?", "<b>No</b>"), ("Does it share the user’s location?", "<b>No</b>"),
  ("Can users buy digital goods?", "<b>No</b>"), ("Is it a web browser or search engine?", "<b>No</b>")]),
 "<p>Save, continue and submit. Expect the lowest rating, such as 3+ or Everyone.</p>",
 "<h3>Data safety</h3>",
 table([("Does your app collect or share any of the required user data types?", "<b>No</b>")]),
 "<p>Then review and submit. Your listing will say that no data is collected and none is shared.</p>",
 note("<b>Why “No” is true.</b> Google counts data as collected only when it’s sent off the phone. Thunder reads app usage and Bluetooth names, but it has no internet permission and keeps everything on the phone. I also turned off Android’s cloud backup for it."))
sec("Fill in the store listing",
 path("Your app", "Grow users", "Store presence", "Main store listing"),
 table([("App name", "Thunder: Battery Monitor"), ("Short description", e(T["02"])), ("Full description", "Paste from <b>03 full description.txt</b>"),
  ("App icon", "2 Store images / <b>icon-512.png</b>"), ("Feature graphic", "2 Store images / <b>feature-graphic.png</b>"), ("Video", "Leave empty. The review video isn’t an advert."),
  ("Phone screenshots", "All 8 from <b>screenshots-phone</b>, in number order"), ("7-inch tablet screenshots", "All 4 from <b>screenshots-tablet</b>"),
  ("10-inch tablet screenshots", "The same 4 from <b>screenshots-tablet</b>"), ("Alt text for images", "Paste from <b>08 image descriptions (alt text).txt</b>")], "Field"),
 '<div class="figs">' + "".join(img(f"screenshots-phone/{n}.png", str(i+1)) for i, n in enumerate(["01-now","02-charging","03-health","04-usage","05-alarms","06-screen-off","07-history","08-private"])) + "</div>",
 note("Keep the order. The green liquid runs on from one image to the next, draining and then charging again."),
 "<h3 class='pb'>Store settings</h3>", path("Your app", "Grow users", "Store presence", "Store settings"),
 table([("App or game", "App"), ("Category", "<b>Tools</b>"), ("Tags", "Choose only ones that fit, such as battery or system tools, from Google’s list"), ("Email", "hello@debayan.space"), ("Phone", "Leave empty. It would be public."),
  ("Website", "https://debayan.space/thunder"), ("External marketing", "Your choice. On lets Google advertise Thunder outside Play.")], "Field"),
 "<p>Google Play has no field for terms of service. Yours are at <b>debayan.space/thunder/tos</b>, and the help page is at <b>debayan.space/thunder/support</b>. Use the help page when you reply to users.</p>")
sec("Upload the app to closed testing",
 path("Your app", "Test and release", "Testing", "Closed testing", "Manage track"),
 "<h3>Countries and testers</h3>",
 steps("In <b>Countries / regions</b>, add every country. At the least, add every country your testers live in.",
  "In <b>Testers</b>, choose Email, then Create email list. Name it <b>Thunder testers</b> and add at least <b>15</b> Gmail addresses. You need 12, and a few always drop out.",
  "Feedback email: <b>hello@debayan.space</b>. Save."),
 "<h3>The release</h3>",
 steps("Choose <b>Create new release</b>.", "Upload <b>1 App bundle / thunder-1.0.1-vc2.aab</b>. It should show version 2 (1.0.1).", "Release name: <b>1.0.1</b>", "Paste the release notes, including the en-US tags.", "Choose Next and read any errors or warnings."),
 paste("04", "04 release notes 1.0.1.txt"),
 "<h3 class='pb'>Foreground service declaration</h3>",
 "<p>Google asks for this once it sees the bundle. It’s also in App content, under Foreground service permissions. This is the form reviewers look at most closely.</p>",
 table([("Which type?", "<b>Special use</b>"), ("Which task or use case?", "<b>Other</b>, then paste the text below"), ("Video link", "The YouTube link from step 1")]),
 paste("05", "05 foreground service - what it does.txt"), paste("06", "06 foreground service - if delayed or interrupted.txt"),
 "<h3>Send it for review</h3>", path("Your app", "Publishing overview", "Send changes for review"),
 "<p>The first review can take several days. The testers’ link works only after the release is published.</p>",
 note("If Play Console offers <b>Automatic protection</b> or protection against redistribution, leave it off. Thunder is open source and also on GitHub."))
sec("Run the 14-day test",
 "<p>Your Play account is a personal one made after 13 November 2023, so Google requires <b>at least 12 testers, opted in for 14 days in a row</b>, before Thunder can go public. This is per app, so Alarmzy’s test doesn’t count.</p>",
 steps("Copy the opt-in link from the Testers tab and send it with the message below.", "Check the number of opted-in testers on the Dashboard. The 14 days count only once <b>12 are in</b>.", "Ask people to stay opted in. If someone leaves and comes back, their 14 days start again.",
  "Write down what testers say, and what you change. Google asks about it in step 9.", "Fix real problems with an update to the same track. Each upload needs a higher version code: the next one is <b>3</b>."),
 paste("09", "09 message to testers.txt"),
 note("If you or a tester has the GitHub version and you let Google make the key in step 4, uninstall it first. With your own key, there’s no need."))
sec("Apply for production",
 path("Your app", "Dashboard", "Apply for production"),
 "<p>The button appears after 14 days with 12 testers. Google usually answers within 7 days. These are starting points: <b>change them to what really happened</b>.</p>",
 table([("How easy was it to recruit testers?", "Your honest choice"), ("Did testers use all the features?", "[Say what they used.] For example: testers used live readings, charging, health, alarms and widgets on [number] phone models."),
  ("Did they use it as real users would?", "[Yes or no, and why.] For example: they kept it installed on their own phones and used it through normal days and charges."),
  ("What feedback did you get, and how?", "[The real points.] I collected feedback by email and direct messages."),
  ("Who is your app for?", "Android users aged 13 and over who want to know how fast their battery drains and charges, how much capacity it has lost, and which apps use it."),
  ("What value does it give?", "It shows live current and power, measures real battery capacity from the user’s own charges, and alerts them at a charge level they choose. It works without an account or internet access."),
  ("Expected installs in the first year", "Your honest guess. The lowest range is fine."),
  ("What did you change because of the test?", "[List the real fixes, with version numbers.]"),
  ("How did you decide it’s ready?", "[For example: no open crashes in Android vitals, the reported problems were fixed, and testers confirmed it.]")], "Question", "Draft answer"))
sec("Go live",
 path("Your app", "Test and release", "Production"),
 steps("Add countries: all of them, unless you want to start with India.", "Create a release and add the version you tested from the library.", "Use the same release notes, updated if anything changed.", "Send it for review from Publishing overview.",
  "Once it’s live, open the listing on your phone and install it from there."),
 "<p>The address will be <b>play.google.com/store/apps/details?id=dev.redfox.thunder</b>.</p>",
 "<h3>If Google rejects something</h3>",
 table([("Foreground service", "Check that the video opens in a private browser window, and that the form says Special use. Then reply with the text from file 05."), ("Usage access or installed apps", "Thunder asks only when the user opens the Usage tab, says why first, and doesn’t request the permission to see all apps."),
  ("Privacy policy", "Check that the link opens. It’s also in the app: Settings, then Data, then Privacy policy."), ("Anything else", "Give Claude the exact email text, together with <b>10 notes for Claude on another account.txt</b>.")], "It mentions", "What to do"))

sec("Update Thunder later",
 "<p>You’ll need this if testers find a problem. Nothing here depends on the old Mac account.</p>",
 "<h3>The easy way</h3>",
 steps("Open Claude Code and start with the text in <b>4 Text to paste / 10 notes for Claude on another account.txt</b>.", "Add what you want changed at the end.", "Give it the unzipped <b>Thunder Signing</b> folder’s location when it’s time to build."),
 "<h3>By hand</h3>",
 steps("Install Android Studio and open the project from <b>github.com/Redfox-OSS/Thunder</b>.",
  "Copy <b>keystore.properties</b> from your key zip into the project’s main folder. Change its <b>storeFile</b> line to where the .jks file is now.",
  "In <b>app/build.gradle.kts</b>, raise <b>versionCode</b> to 3 and <b>versionName</b> to 1.0.2.",
  "In the project’s Terminal, run:<pre class='cmd'>./gradlew :app:bundleRelease</pre>",
  "Upload <b>app/build/outputs/bundle/release/app-release.aab</b> to the closed testing track."),
 note("Never upload a build made without keystore.properties. It would be signed with a test key, and Play would reject it.", "warn"),
 "<h3>GitHub version (optional)</h3>",
 "<p>GitHub still offers 1.0.0. To update it, open the repo’s Releases page, draft a new release with the tag <b>v1.0.1</b>, attach <b>6 GitHub release (optional) / Thunder-1.0.1.apk</b>, and paste in the text from SHA-256.txt.</p>")

toc = "".join(f"<li><span>{e(t)}</span></li>" for t, _ in S)
body = "".join(f'<section><h2><em>{i}</em>{e(t)}</h2>{b}</section>' for i, (t, b) in enumerate(S, 1))
pathlib.Path(sys.argv[2]).write_text(f'''<!doctype html><html lang="en"><meta charset="utf-8"><title>Thunder: Google Play guide</title><style>
@font-face{{font-family:Inter;src:url(/font.ttf);font-weight:100 900}}
@page{{size:A4}}*{{box-sizing:border-box}}body{{margin:0;font:400 11pt/1.5 Inter,sans-serif;color:#1b211d}}
h1{{font-weight:600;font-size:28pt;line-height:1.08;letter-spacing:-.03em;margin:14px 0 10px}}.lead{{font-size:13pt;color:#4a554e;margin:0 0 20px;max-width:34em}}
.logo{{width:44px;border-radius:13px}}h2{{font-weight:600;font-size:20pt;line-height:1.2;letter-spacing:-.02em;margin:0 0 10px;display:flex;gap:12px;align-items:center;break-after:avoid}}
h2 em{{flex:none;font-style:normal;font-size:13pt;width:34px;height:34px;border-radius:10px;background:#63D687;color:#06281a;display:grid;place-items:center;letter-spacing:0}}
h3{{font-size:13pt;font-weight:600;margin:20px 0 6px;break-after:avoid}}section,.pb{{break-before:page}}.pb{{margin-top:0}}p{{margin:8px 0}}
.path{{color:#1d6b45;font-weight:600;font-size:10pt;break-after:avoid}}.path i{{font-style:normal;color:#9bb3a5;margin:0 2px}}
table{{width:100%;border-collapse:collapse;margin:10px 0 14px}}th{{text-align:left;font-size:9.5pt;font-weight:600;color:#5c6a61;padding:4px 10px;border-bottom:1.5px solid #1b211d}}
td{{padding:7px 10px;border-bottom:1px solid #dbe3de;vertical-align:top}}td:first-child{{width:36%;color:#38423c}}tr{{break-inside:avoid}}
ol{{margin:8px 0;padding-left:24px}}li{{margin:6px 0;padding-left:4px}}li::marker{{font-weight:600;color:#1d6b45}}
.note,.warn{{border-radius:10px;padding:11px 14px;margin:12px 0;background:#eaf7ef;break-inside:avoid}}.warn{{background:#fdf0dc}}
.paste{{border:1px solid #cfdad3;border-radius:10px;margin:10px 0;break-inside:avoid}}.paste>b{{display:block;font-size:9.5pt;padding:7px 14px;border-bottom:1px solid #dbe3de;color:#1d6b45}}
pre{{font:400 10pt/1.45 Inter,sans-serif;white-space:pre-wrap;margin:0;padding:10px 14px}}.cmd,code{{font-family:Menlo,monospace;font-size:8.8pt}}.cmd{{background:#111112;color:#e8f3ec;border-radius:8px;margin:6px 0}}
.toc{{columns:2;column-gap:30px;margin:8px 0 18px}}.toc li{{break-inside:avoid;margin:2px 0}}
.figs{{display:grid;grid-template-columns:repeat(8,1fr);gap:6px;margin:12px 0;break-inside:avoid}}figure{{margin:0;text-align:center;font-size:8.5pt;color:#5c6a61}}figure img{{width:100%;border-radius:5px;display:block;margin-bottom:2px}}
</style><body><img class="logo" src="/store/icon-512.png"><h1>Thunder on Google Play</h1>
<p class="lead">Do the steps in order. Every box you need to fill is listed with what to put in it. Copy long text from the files, not from this PDF, so the line breaks stay right.</p>
<h3>The steps</h3><ol class="toc">{toc}</ol>
<h3>What’s in the folder</h3>{table([("1 App bundle","The signed app to upload: version 1.0.1, code 2"),("2 Store images","Icon, feature graphic, 8 phone and 4 tablet screenshots"),("3 Review video","For Google’s reviewers only"),("4 Text to paste","All the text, one file per box"),("5 Key ownership proof","A signed file, needed only if Google asks"),("6 GitHub release","The same version as an APK, for GitHub only")],"Folder","What it is")}
<h3>What you need besides this folder</h3><p>Your Google Play login, your YouTube login, <b>Thunder Signing Key.zip</b> from your Drive, and the Gmail addresses of about 15 testers.</p><h3>How long it takes</h3><p>Filling everything in takes an afternoon. Then allow a few days for the first review, <b>14 full days</b> of testing with 12 people, and up to about 7 days for Google to approve production. Going public before mid-January isn’t possible.</p>
{note("I checked these steps against Google’s help pages on 27 December 2026, but I couldn’t see inside your Play Console. A menu or button may have a slightly different name.")}
{body}</body></html>''')
