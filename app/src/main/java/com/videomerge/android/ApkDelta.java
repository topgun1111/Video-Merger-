package com.videomerge.android;
import java.io.*;
import java.security.MessageDigest;
public final class ApkDelta {
 public static String sha(File f)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}StringBuilder s=new StringBuilder();for(byte b:d.digest())s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return s.toString();}
 public static void apply(File base,File patch,File output,long expected)throws IOException{
  try(RandomAccessFile src=new RandomAccessFile(base,"r");DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(patch)));BufferedOutputStream out=new BufferedOutputStream(new FileOutputStream(output))){
   if(in.readInt()!=0x564d4431||in.readLong()!=expected||expected<=0)throw new IOException("Invalid patch header");long written=0;byte[] buf=new byte[65536];
   while(true){int op=in.readUnsignedByte();if(op==255)break;long offset=op==0?in.readLong():0;if(op!=0&&op!=1)throw new IOException("Invalid operation");long n=Integer.toUnsignedLong(in.readInt());if(n==0||n>expected-written||op==0&&(offset<0||offset>src.length()||n>src.length()-offset))throw new IOException("Invalid patch range");if(op==0)src.seek(offset);written+=n;while(n>0){int len=(int)Math.min(n,buf.length);if(op==0)src.readFully(buf,0,len);else in.readFully(buf,0,len);out.write(buf,0,len);n-=len;}}
   if(written!=expected||in.read()!=-1)throw new IOException("Incomplete patch");
  }
 }
}
