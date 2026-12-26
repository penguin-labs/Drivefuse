// SPDX-License-Identifier: LGPL-2.1-only
package com.winlator;

import java.io.*;
import java.nio.file.*;
import java.util.regex.*;
import java.util.zip.*;

/** Unpack the original Squirrel payload without running the .NET bootstrapper. */
final class DirectInstall {
    private static final Pattern FULL=Pattern.compile("DiscordCanary-([0-9]{1,9}(?:\\.[0-9]{1,9}){1,5})-full\\.nupkg");
    private static final String LIB="lib/net45/";
    private static final long MB=1024L*1024;

    private static long u32(byte[] b,int i){
        return (b[i]&255L)|((b[i+1]&255L)<<8)|((b[i+2]&255L)<<16)|((b[i+3]&255L)<<24);
    }
    // A signed setup file has PE resources and a certificate after its embedded ZIP.
    static long offset(File file)throws IOException{
        try(RandomAccessFile in=new RandomAccessFile(file,"r")){
            byte[] block=new byte[65536+21];
            for(long end=in.length();end>0;){
                long pos=Math.max(0,end-65536);
                int len=(int)Math.min(block.length,in.length()-pos);
                in.seek(pos);in.readFully(block,0,len);
                for(int i=len-22;i>=0;i--){
                    if(u32(block,i)!=0x06054b50L)continue;
                    long dir=pos+i-u32(block,i+12), start=dir-u32(block,i+16);
                    if(start<0||dir<=start)continue;
                    in.seek(dir);if(in.readInt()!=0x504b0102)continue;
                    in.seek(start);if(in.readInt()==0x504b0304)return start;
                }
                end=pos;
            }
        }
        throw new IOException("No embedded Canary package found");
    }
    private static long write(InputStream in,Path path,long remaining)throws IOException{
        byte[] b=new byte[65536];int n;
        try(OutputStream out=Files.newOutputStream(path,StandardOpenOption.CREATE_NEW)){
            while((n=in.read(b))!=-1){
                remaining-=n;
                if(remaining<0)throw new IOException("Package exceeds size limit");
                out.write(b,0,n);
            }
        }
        return remaining;
    }
    static Path child(Path root,String name)throws IOException{
        if(name.startsWith("/")||name.contains("\\")||name.contains(":"))throw new IOException("Invalid path");
        for(String s:name.split("/",-1))if(s.equals("..")||s.equals(".")||s.isEmpty())throw new IOException("Invalid path");
        Path dest=root.resolve(name).normalize();
        if(!dest.startsWith(root))throw new IOException("Invalid path");
        return dest;
    }
    private static void clean(File root){
        File[] list=root.listFiles();
        if(list!=null)for(File f:list){if(f.isDirectory()&&!Files.isSymbolicLink(f.toPath()))clean(f);else f.delete();}
        root.delete();
    }
    static File install(File setup, File user)throws IOException{
        if(!CanaryFiles.windowsProgram(setup)||setup.length()>CanaryFiles.LIMIT)throw new IOException("Invalid installer");
        if(user.getUsableSpace()<750*MB)throw new IOException("Free at least 750 MiB first");
        Path base=user.toPath();
        for(String name:new String[]{"AppData","Local","DiscordCanary"}){
            base=base.resolve(name);
            if(Files.isSymbolicLink(base))throw new IOException("Unexpected profile link");
            if(!Files.exists(base))Files.createDirectory(base);
        }
        Path stage=Files.createTempDirectory(base,".unpack-");
        try{
            Path packages=Files.createDirectory(stage.resolve("packages"));
            String version=null;
            Path pkg=null;
            try(FileInputStream raw=new FileInputStream(setup)){
                raw.getChannel().position(offset(setup));
                try(ZipInputStream outer=new ZipInputStream(new BufferedInputStream(raw,65536))){
                    ZipEntry e;
                    while((e=outer.getNextEntry())!=null){
                        String name=e.getName();
                        Matcher m=FULL.matcher(name);
                        if(m.matches()&&pkg==null){
                            version=m.group(1);pkg=packages.resolve(name);
                            write(outer,pkg,512*MB);
                        }else if(name.equals("Update.exe"))write(outer,stage.resolve(name),16*MB);
                        else if(name.equals("RELEASES"))write(outer,packages.resolve(name),MB);
                        else throw new IOException("Unexpected installer format");
                    }
                }
            }
            if(pkg==null||!CanaryFiles.windowsProgram(stage.resolve("Update.exe").toFile())||!Files.exists(packages.resolve("RELEASES")))
                throw new IOException("Missing installer components");
            Path app=Files.createDirectory(stage.resolve("app-"+version));
            long remaining=1024*MB;
            try(ZipFile zip=new ZipFile(pkg.toFile())){
                if(zip.size()>5000)throw new IOException("Too many files");
                java.util.Enumeration<? extends ZipEntry> entries=zip.entries();
                while(entries.hasMoreElements()){
                    ZipEntry entry=entries.nextElement();
                    if(entry.isDirectory()||!entry.getName().startsWith(LIB))continue;
                    Path target=child(app,entry.getName().substring(LIB.length()));
                    Files.createDirectories(target.getParent());
                    CRC32 crc=new CRC32();
                    try(CheckedInputStream in=new CheckedInputStream(zip.getInputStream(entry),crc)){
                        remaining=write(in,target,remaining);
                    }
                    if(crc.getValue()!=entry.getCrc())throw new IOException("Corrupt application file");
                }
            }
            if(!CanaryFiles.windowsProgram(app.resolve("DiscordCanary.exe").toFile())||!Files.exists(app.resolve("resources.pak")))
                throw new IOException("Desktop client missing");
            Path dest=base.resolve(app.getFileName());
            if(Files.exists(dest))throw new IOException("Version directory already exists");
            for(String name:new String[]{"packages","Update.exe"}){
                Path target=base.resolve(name);
                if(!Files.exists(target,LinkOption.NOFOLLOW_LINKS))Files.move(stage.resolve(name),target);
            }
            Files.move(app,dest,StandardCopyOption.ATOMIC_MOVE);
            return dest.resolve("DiscordCanary.exe").toFile();
        }finally{clean(stage.toFile());}
    }
}