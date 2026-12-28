#!/usr/bin/env python3
"""Type-check the real StoreMap configuration statements against a minimal
signature model of osmdroid's public IConfigurationProvider API.
This is NOT compilation against Android SDK or osmdroid AAR.
"""
from pathlib import Path
from tempfile import TemporaryDirectory
import re
import subprocess

root = Path(__file__).resolve().parents[1]
source = (root / 'app/src/main/java/pk/edu/nfciet/shopease/StoreMap.java').read_text()
block = re.search(r'^\s*(IConfigurationProvider c=Configuration\.getInstance\(\);.*?)\n\s*osm=new org\.osmdroid\.views\.MapView', source, re.M | re.S)
if not block:
    raise SystemExit("FAIL: expected configuration block missing")
statements = block.group(1)
header = """import java.io.File;
class ConfigContract {
  interface Context {}
  interface SharedPreferences {}
  interface IConfigurationProvider {
    void load(Context ctx, SharedPreferences preferences);
    void setOsmdroidBasePath(File path);
    void setOsmdroidTileCache(File path);
    void setUserAgentValue(String userAgentValue);
  }
  static class Configuration {
    static IConfigurationProvider getInstance() { return null; }
  }
  static class Activity {
    Context getApplicationContext() { return null; }
    SharedPreferences getSharedPreferences(String name, int mode) { return null; }
    File getCacheDir() { return null; }
  }
  void configure(Activity activity) {
"""
with TemporaryDirectory() as tmp:
    compiler = Path(tmp) / "CompileCheck.java"
    compiler.write_text("""
import javax.tools.ToolProvider;
public class CompileCheck {
  public static void main(String[] args) {
    var javac = ToolProvider.getSystemJavaCompiler();
    if (javac == null) throw new IllegalStateException("Java compiler module unavailable");
    System.exit(javac.run(null, System.out, System.err, args));
  }
}
""")
    path = Path(tmp) / "ConfigContract.java"
    command = ["java", str(compiler), str(path)]
    path.write_text(header + statements + "\n  }\n}\n")
    good = subprocess.run(command, capture_output=True, text=True)
    if good.returncode:
        raise SystemExit("FAIL: corrected configuration block\n" + good.stderr)
    path.write_text(header + statements.replace("IConfigurationProvider c=", "Configuration c=", 1) + "\n  }\n}\n")
    bad = subprocess.run(command, capture_output=True, text=True)
    if not bad.returncode or "incompatible types" not in bad.stderr:
        raise SystemExit("FAIL: previous incompatible declaration was not rejected")
    print("PASS: corrected actual configuration block type-checks against documented signature model")
    print("PASS: previous declaration reproduces incompatible type error (negative control)")
    print("Scope: javac signature model only; Android SDK and actual osmdroid AAR are not used.")
