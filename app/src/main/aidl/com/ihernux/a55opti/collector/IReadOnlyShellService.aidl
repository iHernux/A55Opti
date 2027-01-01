package com.ihernux.a55opti.collector;

import com.ihernux.a55opti.collector.ICompileGuard;

/**
 * Siki beyaz listeli Shizuku shell servisi.
 * Rasgele komut dizisi alan metod yoktur; yalniz sabit denetimli islemler vardir.
 */
interface IReadOnlyShellService {
    String dumpPackageDexopt() = 0;
    String dumpSinglePackageDexopt(String packageName) = 1;
    String dumpThermalStatus() = 2;
    String dumpSystemUiGfxInfo() = 3;
    String dumpHardwareHealth() = 4;
    int readAutoBlockerState() = 5;
    String compilePackageSpeedProfile(String packageName, boolean refresh, ICompileGuard guard) = 6;
    // 7 retired. Global maintenance is not exposed.
    String measureAba(String packageName, ICompileGuard guard) = 8;
    int rebootDevice() = 9;
    String observeInstallProfile(String packageName, ICompileGuard guard) = 10;
    void destroy() = 16777114;
}
