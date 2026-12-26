"""Apply the Finch overlay to a clean, pinned Winlator source checkout."""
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

edit(root/'build.gradle', "applicationId 'com.winlator'", "applicationId 'com.finchbox'")
manifest = main/'AndroidManifest.xml'
edit(manifest, 'com.winlator.FileProvider', 'com.finchbox.FileProvider')
edit(manifest, 'android:label="@string/app_name"', 'android:allowBackup="false" android:label="Finch"')
for p in java.rglob('*.java'):
    s = p.read_text()
    updated = s.replace('/data/data/com.winlator/', '/data/data/com.finchbox/').replace('"com.winlator.FileProvider"', '"com.finchbox.FileProvider"')
    if updated != s:
        p.write_text(updated)

for perm in ['READ_EXTERNAL_STORAGE','WRITE_EXTERNAL_STORAGE']:
    edit(manifest, f'<uses-permission android:name="android.permission.{perm}"/>','')
edit(manifest, 'android:allowBackup="false"', 'android:allowBackup="false" android:usesCleartextTraffic="false"')
for name in ('Finch.java','CanaryFiles.java','DirectInstall.java'):
    shutil.copy(Path('finch')/name, java/name)
activity = java/'MainActivity.java'
edit(activity, 'private Fragment currentFragment;', '''private Fragment currentFragment;
    public Finch finch;
    public void runtimeReady(boolean ok) {
        if (finch==null || isFinishing() || isDestroyed()) return;
        if(ok) finch.refresh();
        else finch.error("Runtime setup failed. Check free storage and retry.");
    }''')
edit(activity,'setContentView(R.layout.main_activity);','''if (!getIntent().getBooleanExtra("edit_input_controls", false)) {
            finch = new Finch(this);
            return;
        }
        setContentView(R.layout.main_activity);''')
edit(activity,'public void onBackPressed() {','''public void onBackPressed() {
        if(finch!=null) {
            if(!finch.busy) finish();
            return;
        }''')
installer = java/'xenvironment/RootFSInstaller.java'
edit(installer,'dialog.closeOnUiThread();','''dialog.closeOnUiThread();
            activity.runOnUiThread(() -> activity.runtimeReady(success));''')
display = java/'XServerDisplayActivity.java'
edit(display,'menu.findItem(R.id.menu_item_logs).setVisible(enableLogs);',
     'menu.findItem(R.id.menu_item_logs).setVisible(true).setTitle("Runtime tools");')
edit(display,'debugDialog.show();','Finch.tools(this);')
edit(display,'guestProgramLauncherComponent.setTerminationCallback((status) -> exit());','''guestProgramLauncherComponent.setTerminationCallback((status) -> {
            Finch.event(this, false, "Wine exited with status " + status);
            getSharedPreferences(Finch.PREF,0).edit().putInt("lastExit",status).commit();
            exit();
        });''')
edit(display,'flags[0] = true;', '''flags[0] = true;
                    Finch.event(XServerDisplayActivity.this,false,"First Wine window visible");''')
for path in [activity, display, installer, java/'core/AppUtils.java']:
    path.write_text('// Modified for Finch on 2026-12-26. See finch/prepare.py.\n' + path.read_text())

edit(manifest, '@mipmap/ic_launcher','@drawable/finch_icon')
shutil.copy('finch/finch_icon.xml', main/'res/drawable/finch_icon.xml')

edit(activity, 'super.onActivityResult(requestCode, resultCode, data);','''super.onActivityResult(requestCode, resultCode, data);
        if(finch!=null && resultCode==RESULT_OK && data!=null && data.getData()!=null)
            finch.document(requestCode,data.getData());''')
edit(display,'private String getWineStartCommand() {',r'''private String getWineStartCommand() {
        if(getIntent().getBooleanExtra("finch_mono",false))
            return "C:\\windows\\winhandler.exe /dir C:\\windows\\system32 \"msiexec.exe\" /i C:\\FinchMono.msi /qb /norestart";''')
edit(display,'navigationView.setNavigationItemSelectedListener(this);','''navigationView.getMenu().add(0, 77550, 0, "Keyboard shortcuts");
        navigationView.setNavigationItemSelectedListener(this);''')
edit(display,'case R.id.menu_item_keyboard:', '''case 77550:
                drawerLayout.closeDrawers();
                Finch.keys(this,xServer);
                break;
            case R.id.menu_item_keyboard:''')
