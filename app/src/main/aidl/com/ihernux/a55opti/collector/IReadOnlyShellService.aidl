package com.ihernux.a55opti.collector;

import com.ihernux.a55opti.collector.ICompileGuard;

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
    String compilePackageSpeedProfile(String packageName, boolean refresh, ICompileGuard guard);
    String runBackgroundDexoptJob(ICompileGuard guard);
    String measureAba(String packageName, ICompileGuard guard);
    int rebootDevice();
    void destroy();
}
