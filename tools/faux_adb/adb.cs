// Faux adb pour tester provision.bat sans téléphone : note chaque appel et répond comme un Qin.
using System;
using System.IO;

static class FauxAdb {
    static int Main(string[] args) {
        string dir = Environment.GetEnvironmentVariable("FAUX_DIR");
        string mode = Environment.GetEnvironmentVariable("FAUX_MODE") ?? "";   // neuf, maj, compte, pin, appli
        string line = string.Join(" ", args);
        File.AppendAllText(Path.Combine(dir, "appels.txt"), line + "\n");
        string owner = Path.Combine(dir, "proprietaire");
        if (line.Contains("set-device-owner")) {
            if (mode == "compte") { Console.WriteLine("Not allowed: there are already some accounts"); return 1; }
            File.WriteAllText(owner, "");
        }
        if (line.Contains("dumpsys device_policy") && (mode == "maj" || File.Exists(owner)))
            Console.WriteLine("admin=ComponentInfo{com.qin.gardien/com.qin.gardien.AdminReceiver}");
        if (line.Contains("SET_PIN"))
            Console.WriteLine(mode == "pin" ? "Broadcast completed: result=0, data=\"REFUSE\"" : "Broadcast completed: result=1, data=\"OK\"");
        if (args[0] == "install" && line.Contains("waze") && mode == "appli") { Console.WriteLine("Failure"); return 1; }
        return 0;
    }
}
