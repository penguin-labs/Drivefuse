package com.winlator;
import java.nio.file.*;
import java.io.*;
public class DirectTest {
    public static void main(String[] args)throws Exception{
        File user=Files.createTempDirectory("finch-user").toFile();
        for(String path:new String[]{"../other","/absolute","x/../../other","a\\b","a:b"}){
            try{DirectInstall.child(user.toPath(),path);throw new AssertionError();}
            catch(IOException expected){}
        }
        File exe=DirectInstall.install(new File(args[0]),user);
        if(!exe.equals(CanaryFiles.installed(user)))throw new AssertionError();
        System.out.println("Verified desktop payload "+exe.getParentFile().getName()+" bytes "+exe.length());
    }
}