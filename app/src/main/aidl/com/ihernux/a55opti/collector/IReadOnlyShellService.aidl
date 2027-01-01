package com.ihernux.a55opti.collector;

/**
 * Siki beyaz listeli Shizuku shell servisi.
 * Rasgele komut dizisi alan metod yoktur; yalniz sabit denetimli islemler vardir.
 */
interface IReadOnlyShellService {
    String dumpPackageDexopt();
    String dumpSinglePackageDexopt(String packageName);
    String dumpThermalStatus();
    String dumpSystemUiGfxInfo();
    String dumpHardwareHealth();
    int readAutoBlockerState();
    String compilePackageSpeedProfile(String packageName, boolean refresh);
    String runBackgroundDexoptJob();
    int rebootDevice();
    void destroy();
}
