"""Apply the Deskport overlay to a clean, pinned Winlator source checkout."""
from pathlib import Path
import shutil

root = Path('runtime/app')
main = root / 'src/main'
java = main / 'java/com/winlator'

def edit(path, old, new):
    s = path.read_text()
    if old not in s:
        raise ValueError(f"Missing patch context in {path}: {old[:80]}")
    path.write_text(s.replace(old, new))

edit(root/'build.gradle', "applicationId 'com.winlator'", "applicationId 'com.deskport'")
manifest = main/'AndroidManifest.xml'
edit(manifest, 'com.winlator.FileProvider', 'com.deskport.FileProvider')
edit(manifest, 'android:label="@string/app_name"', 'android:allowBackup="false" android:label="Deskport"')
for p in java.rglob('*.java'):
    s = p.read_text()
    updated = s.replace('/data/data/com.winlator/', '/data/data/com.deskport/').replace('"com.winlator.FileProvider"', '"com.deskport.FileProvider"')
    if updated != s:
        p.write_text(updated)

for perm in ['READ_EXTERNAL_STORAGE','WRITE_EXTERNAL_STORAGE']:
    edit(manifest, f'<uses-permission android:name="android.permission.{perm}"/>','')
edit(manifest, 'android:allowBackup="false"', 'android:allowBackup="false" android:usesCleartextTraffic="false"')
for name in ('Deskport.java','WindowsFiles.java'):
    shutil.copy(Path('deskport')/name, java/name)
activity = java/'MainActivity.java'
edit(activity, 'private Fragment currentFragment;', '''private Fragment currentFragment;
    public Deskport deskport;
    public void runtimeReady(boolean ok) {
        if (deskport==null || isFinishing() || isDestroyed()) return;
        if(ok) deskport.refresh();
        else deskport.error("Runtime setup failed. Check free storage and retry.");
    }''')
edit(activity,'setContentView(R.layout.main_activity);','''if (!getIntent().getBooleanExtra("edit_input_controls", false)) {
            deskport = new Deskport(this);
            return;
        }
        setContentView(R.layout.main_activity);''')
edit(activity,'public void onBackPressed() {','''public void onBackPressed() {
        if(deskport!=null) {
            if(!deskport.busy) finish();
            return;
        }''')
installer = java/'xenvironment/RootFSInstaller.java'
edit(installer,'dialog.closeOnUiThread();','''dialog.closeOnUiThread();
            activity.runOnUiThread(() -> activity.runtimeReady(success));''')
display = java/'XServerDisplayActivity.java'
edit(display,'menu.findItem(R.id.menu_item_logs).setVisible(enableLogs);',
     'menu.findItem(R.id.menu_item_logs).setVisible(true).setTitle("Runtime tools");')
edit(display,'debugDialog.show();','Deskport.tools(this);')
edit(display,'guestProgramLauncherComponent.setTerminationCallback((status) -> exit());','''guestProgramLauncherComponent.setTerminationCallback((status) -> {
            Deskport.event(this, false, "Wine exited with status " + status);
            getSharedPreferences(Deskport.PREF,0).edit().putInt("lastExit",status).commit();
            exit();
        });''')
edit(display,'flags[0] = true;', '''flags[0] = true;
                    Deskport.event(XServerDisplayActivity.this,false,"First Wine window visible");''')
for path in [activity, display, installer, java/'core/AppUtils.java']:
    path.write_text('// Modified for Deskport on 2026-12-26. See deskport/prepare.py.\n' + path.read_text())

edit(manifest, '@mipmap/ic_launcher','@drawable/deskport_icon')
shutil.copy('deskport/deskport_icon.xml', main/'res/drawable/deskport_icon.xml')

edit(activity, 'super.onActivityResult(requestCode, resultCode, data);','''super.onActivityResult(requestCode, resultCode, data);
        if(deskport!=null && resultCode==RESULT_OK && data!=null && data.getData()!=null)
            deskport.document(requestCode,data.getData());''')
edit(display,'private String getWineStartCommand() {',r'''private String getWineStartCommand() {
        if(getIntent().getBooleanExtra("deskport_mono",false))
            return "C:\\windows\\winhandler.exe /dir C:\\windows\\system32 \"msiexec.exe\" /i C:\\DeskportMono.msi /qb /norestart";''')
edit(display,'navigationView.setNavigationItemSelectedListener(this);','''navigationView.getMenu().add(0, 77550, 0, "Keyboard shortcuts");
        navigationView.setNavigationItemSelectedListener(this);''')
edit(display,'case R.id.menu_item_keyboard:', '''case 77550:
                drawerLayout.closeDrawers();
                Deskport.keys(this,xServer);
                break;
            case R.id.menu_item_keyboard:''')

edit(root/'build.gradle', 'dependencies {', """dependencies {
    implementation 'androidx.browser:browser:1.5.0'""")
