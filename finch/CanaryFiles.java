// SPDX-License-Identifier: LGPL-2.1-only
package com.winlator;

import java.io.*;
import java.net.URL;
import java.nio.file.*;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

/** Only the official Windows Canary distribution, never user-supplied links. */
final class CanaryFiles {
    static final String ENDPOINT = "https://discord.com/api/downloads/distributions/app/installers/latest?platform=win&channel=canary&arch=x64";
    static final long LIMIT = 512L << 20;

    interface Listener {
        void response(String host, int code);
        void progress(long bytes, long total);
    }

    static boolean trusted(URL url) {
        String h = url.getHost().toLowerCase(Locale.ROOT);
        if (!"https".equals(url.getProtocol()) || url.getUserInfo()!=null ||
                (url.getPort()!=-1 && url.getPort()!=443)) return false;
        for (String domain : new String[]{"discord.com", "discordapp.com", "discordapp.net"})
            if (h.equals(domain) || h.endsWith("." + domain)) return true;
        return false;
    }

    static void download(File dest, Listener listener) throws IOException {
        URL url = new URL(ENDPOINT);
        for (int redirects=0; redirects<=5; redirects++) {
            if (!trusted(url)) throw new IOException("Unexpected download host. Update Finch to continue.");
            HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(45000);
            c.setUseCaches(false);
            c.setRequestProperty("Accept-Encoding", "identity");
            try {
                int status = c.getResponseCode();
                listener.response(url.getHost(), status);
                if (status==301 || status==302 || status==303 || status==307 || status==308) {
                    String location = c.getHeaderField("Location");
                    if (location==null) throw new IOException("Missing download location");
                    url = new URL(url,location);
                    continue;
                }
                if (status!=200) throw new IOException("Discord returned HTTP " + status);
                long total = c.getContentLengthLong();
                if (total > LIMIT) throw new IOException("Installer exceeds 512 MiB");
                try (InputStream in = c.getInputStream()) {
                    save(in, total, dest, listener);
                }
                return;
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }

    static void save(InputStream in, long total, File dest, Listener listener) throws IOException {
        File tmp = new File(dest.getParentFile(), "FinchSetup.part");
        Files.deleteIfExists(tmp.toPath());
        try {
            long count=0, last=0;
            try (OutputStream out=Files.newOutputStream(tmp.toPath(), StandardOpenOption.CREATE_NEW)) {
                byte[] buf=new byte[65536];
                int n;
                while ((n=in.read(buf))!=-1) {
                    count+=n;
                    if (count>LIMIT || Thread.currentThread().isInterrupted()) throw new IOException("Transfer stopped");
                    out.write(buf,0,n);
                    if (count-last>=1048576) {
                        listener.progress(count,total);
                        last=count;
                    }
                }
            }
            if (total>=0 && count!=total) throw new IOException("Incomplete download");
            if (!windowsProgram(tmp)) throw new IOException("Expected a Windows installer");
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            listener.progress(count,count);
        } finally {
            Files.deleteIfExists(tmp.toPath());
        }
    }

    // Format sanity check only. HTTPS supplies transport authenticity.
    static boolean windowsProgram(File f) {
        if (!f.isFile() || Files.isSymbolicLink(f.toPath()) || f.length()<1024) return false;
        try (RandomAccessFile r=new RandomAccessFile(f,"r")) {
            if (r.readUnsignedShort()!=0x4d5a) return false;
            r.seek(60);
            int offset=Integer.reverseBytes(r.readInt());
            if (offset<64 || offset>r.length()-24) return false;
            r.seek(offset);
            if (r.readInt()!=0x50450000) return false;
            int machine=r.readUnsignedShort();
            return machine==0x6486 || machine==0x4c01;
        } catch(IOException e) { return false; }
    }

    static int compareVersion(String a,String b) {
        String[] x=a.substring(4).split("\\."), y=b.substring(4).split("\\.");
        for(int i=0;i<Math.max(x.length,y.length);i++) {
            int u=i<x.length?Integer.parseInt(x[i]):0;
            int v=i<y.length?Integer.parseInt(y[i]):0;
            if(u!=v) return Integer.compare(u,v);
        }
        return 0;
    }

    static File installed(File user) {
        File base=new File(user,"AppData/Local/DiscordCanary");
        File[] dirs=base.listFiles();
        if (dirs==null) return null;
        File best=null;
        for (File dir:dirs) {
            if(!dir.getName().matches("app-[0-9]{1,9}(\\.[0-9]{1,9}){1,5}") ||
                    Files.isSymbolicLink(dir.toPath())) continue;
            File f=new File(dir,"DiscordCanary.exe");
            if (windowsProgram(f) && (best==null || compareVersion(dir.getName(),best.getParentFile().getName())>0))
                best=f;
        }
        return best;
    }
}