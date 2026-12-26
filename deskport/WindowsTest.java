package com.winlator;

import java.io.*;
import java.net.URL;
import java.nio.file.*;
import java.util.Arrays;

public class WindowsTest {
    static void require(boolean test){if(!test)throw new AssertionError();}
    static WindowsFiles.Listener listener=new WindowsFiles.Listener(){
        public void response(String host,int code){}
        public void progress(long count,long total){}
    };
    public static void main(String[] args) throws Exception {
        require(WindowsFiles.trusted(new URL(WindowsFiles.ENDPOINT)));
        require(WindowsFiles.trusted(new URL("https://canary.dl2.discordapp.net/files")));
        for (String url:new String[]{"https://discord.com.invalid", "http://discord.com","https://example.org@discord.com","https://fakediscord.com","https://discord.com:8888"})
            require(!WindowsFiles.trusted(new URL(url)));
        File user=Files.createTempDirectory("deskport-test").toFile();
        byte[] pe=new byte[2048];
        pe[0]=77;pe[1]=90;pe[60]=96;pe[96]=80;pe[97]=69;pe[100]=100;pe[101]=(byte)134;
        for(String v:new String[]{"1.0.10","1.0.9","1.0.10-x","1.0.11"}){
            File exe=new File(user,"AppData/Local/Discord/app-"+v+"/Discord.exe");
            require(exe.getParentFile().mkdirs());
            if(v.equals("1.0.11")){Files.write(exe.toPath(),new byte[1024]);continue;}
            WindowsFiles.save(new ByteArrayInputStream(pe),pe.length,exe,listener);
        }
        File best=WindowsFiles.installed(user);
        require(best.getParentFile().getName().equals("app-1.0.10"));
        for (int i=0;i<2;i++){
            try {
                WindowsFiles.save(new ByteArrayInputStream(i==0?pe:new byte[2048]),i==0?4096:2048,best,listener);
                throw new AssertionError();
            }catch(IOException expected){}
            require(Arrays.equals(pe,Files.readAllBytes(best.toPath())));
            require(!new File(best.getParent(),"DeskportSetup.part").exists());
        }
        System.out.println("Passed host rules, PE validation, version ordering and partial download recovery.");
    }
}