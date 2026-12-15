package com.mesystem.shell;

import java.io.File;

/** Also compiled into the small terminal APK. Relocated ELF strings must not change length. */
final class ShellPaths {
    static final String TERMUX="/data/data/com.termux/files/usr";
    static final ShellPaths ADB=new ShellPaths("/data/local/tmp/meshell",true);
    final String root,home,source,binDir,tools,workspace;
    final boolean adb;
    static ShellPaths local(File data) { return new ShellPaths(data.getAbsolutePath(),false); }
    private ShellPaths(String root,boolean adb) {
        this.root=root; this.adb=adb; home=root+"/home"; source=home+"/source";
        workspace=adb?"/sdcard/MeShell":home+"/projects";
        int length=TERMUX.length()-root.length()-1;
        // Primary profile: toolusr. Additional Android profile digits shorten just the leaf.
        binDir=length>=1 && length<=7?"toolusr".substring(0,length):"toolusr";
        tools=root+"/"+binDir;
    }
    boolean relocatable() { return tools.length()==TERMUX.length() && tools.matches("/[a-zA-Z0-9_/.-]+"); }
}
