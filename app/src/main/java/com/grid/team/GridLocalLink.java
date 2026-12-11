package com.grid.team;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** LAN radio transport: authenticated encrypted TCP, server-controlled half-duplex floor. */
public final class GridLocalLink {
    public static final int PORT = 41741, PCM_BYTES = 640;
    static final int HELLO=1, WELCOME=2, USERS=3, TAKE=4, RELEASE=5, FLOOR=6, AUDIO=7, PING=8, PONG=9, BUSY=10;
    static final SecureRandom RNG = new SecureRandom();
    static byte[] random(int n){byte[] b=new byte[n];RNG.nextBytes(b);return b;}
    public static String newCode(){return Base64.getUrlEncoder().withoutPadding().encodeToString(random(16));}
    static byte[] key(String code){byte[] b=Base64.getUrlDecoder().decode(code.trim());if(b.length!=16)throw new IllegalArgumentException("Неверный код комнаты");return b;}
    static byte[] utf(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static String str(byte[] b){return new String(b,StandardCharsets.UTF_8);}
    static byte[] packet(int type,byte[] data){byte[] p=new byte[data.length+1];p[0]=(byte)type;System.arraycopy(data,0,p,1,data.length);return p;}
    static byte[] payload(byte[] p){return Arrays.copyOfRange(p,1,p.length);}
    static String clean(String s){s=s.replaceAll("[\\p{Cntrl}\\|]"," ").trim();if(s.length()>24)s=s.substring(0,24);return s.isEmpty()?"Operator":s;}
    static void close(Closeable c){if(c!=null)try{c.close();}catch(IOException ignored){}}
    static Thread thread(String n,Runnable r){Thread t=new Thread(r,n);t.setDaemon(true);t.start();return t;}
    static byte[] derive(byte[] master,byte[] a,byte[] b,int dir)throws Exception{Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(master,"HmacSHA256"));m.update(utf("GRID-LAN-v1"));m.update(a);m.update(b);m.update((byte)dir);return Arrays.copyOf(m.doFinal(),16);}
    static final class Channel implements Closeable {
        final Socket s;final DataInputStream in;final DataOutputStream out;final byte[] tx,rx;long txSeq,rxSeq;
        Channel(Socket s,byte[] master,boolean server)throws Exception{
            this.s=s;s.setTcpNoDelay(true);s.setSoTimeout(5000);in=new DataInputStream(new BufferedInputStream(s.getInputStream()));out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            byte[] a=new byte[16],b=new byte[16];
            if(server){in.readFully(a);b=random(16);out.write(b);out.flush();}else{a=random(16);out.write(a);out.flush();in.readFully(b);}
            tx=derive(master,a,b,server?2:1);rx=derive(master,a,b,server?1:2);
        }
        byte[] cipher(int mode,byte[] k,long seq,byte[] p)throws Exception{Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(mode,new SecretKeySpec(k,"AES"),new GCMParameterSpec(128,ByteBuffer.allocate(12).putInt(0).putLong(seq).array()));return c.doFinal(p);}
        synchronized void send(byte[] p)throws Exception{if(p.length<1||p.length>2048)throw new IOException("Invalid frame");byte[] e=cipher(Cipher.ENCRYPT_MODE,tx,txSeq++,p);out.writeShort(e.length);out.write(e);out.flush();}
        byte[] read()throws Exception{int n=in.readUnsignedShort();if(n<17||n>2064)throw new IOException("Invalid frame");byte[] e=new byte[n];in.readFully(e);return cipher(Cipher.DECRYPT_MODE,rx,rxSeq++,e);}
        public void close(){GridLocalLink.close(s);}
    }
    public interface Listener {
        void connected();void users(String names);void floor(boolean mine,String name);void audio(byte[] pcm);void busy();void closed(String reason);
    }
    public interface SocketFactory {Socket create() throws IOException;}
    public static final class Host implements Closeable {
        final ServerSocket server;final byte[] master;final Set<Socket> sockets=ConcurrentHashMap.newKeySet();final List<Peer> peers=new ArrayList<>();final AtomicBoolean running=new AtomicBoolean(true);Peer owner;long floorStart;
        public Host(InetAddress bind,int port,String code)throws Exception{master=key(code);server=new ServerSocket();server.setReuseAddress(true);try{server.bind(new InetSocketAddress(bind,port),8);}catch(Exception e){GridLocalLink.close(server);throw e;}thread("grid-lan-accept",this::accept);thread("grid-lan-floor",()->{while(running.get()){try{Thread.sleep(500);}catch(InterruptedException e){return;}synchronized(this){if(owner!=null&&System.nanoTime()-floorStart>TimeUnit.SECONDS.toNanos(45)){owner=null;broadcastFloor();}}}});}
        public int port(){return server.getLocalPort();}
        void accept(){while(running.get()){try{Socket s=server.accept();if(!running.get()||sockets.size()>=8){GridLocalLink.close(s);continue;}sockets.add(s);thread("grid-lan-peer",()->handle(s));}catch(IOException e){if(running.get())close();}}}
        final class Peer {final Channel ch;final String name;final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(96);Peer(Channel c,String n){ch=c;name=n;}void enqueue(byte[] p){if(!queue.offer(p))ch.close();}void writer(){try{while(!ch.s.isClosed()){byte[] p=queue.poll(1,TimeUnit.SECONDS);if(p!=null)ch.send(p);}}catch(Exception e){ch.close();}}}
        void handle(Socket s){Peer p=null;Channel ch=null;try{ch=new Channel(s,master,true);byte[] h=ch.read();if(h[0]!=HELLO||h.length>128)throw new IOException("Invalid hello");p=new Peer(ch,clean(str(payload(h))));final Peer f=p;
            synchronized(this){if(!running.get())throw new IOException("Closed");peers.add(p);p.enqueue(packet(WELCOME,new byte[0]));broadcastUsers();broadcastFloor();}thread("grid-lan-writer",f::writer);s.setSoTimeout(12000);
            while(running.get()){byte[] b=ch.read();synchronized(this){switch(b[0]){case PING:p.enqueue(packet(PONG,new byte[0]));break;case TAKE:if(owner==null){owner=p;floorStart=System.nanoTime();broadcastFloor();}else if(owner!=p)p.enqueue(packet(BUSY,new byte[0]));break;case RELEASE:if(owner==p){owner=null;broadcastFloor();}break;case AUDIO:if(owner==p&&b.length==PCM_BYTES+1)for(Peer q:peers)if(q!=p)q.enqueue(b);break;default:throw new IOException("Invalid packet");}}}
        }catch(Exception ignored){}finally{GridLocalLink.close(s);sockets.remove(s);if(p!=null)synchronized(this){peers.remove(p);if(owner==p){owner=null;broadcastFloor();}broadcastUsers();}}}
        void broadcastUsers(){StringBuilder b=new StringBuilder();for(Peer p:peers){if(b.length()>0)b.append(" · ");b.append(p.name);}byte[] a=packet(USERS,utf(b.toString()));for(Peer p:peers)p.enqueue(a);}
        void broadcastFloor(){byte[] n=utf(owner==null?"":owner.name);for(Peer p:peers){byte[] a=new byte[n.length+1];a[0]=(byte)(owner==null?0:owner==p?1:2);System.arraycopy(n,0,a,1,n.length);p.enqueue(packet(FLOOR,a));}}
        public void close(){if(!running.getAndSet(false))return;GridLocalLink.close(server);for(Socket s:sockets)GridLocalLink.close(s);}
    }
    public static final class Client implements Closeable {
        final Listener listener;final AtomicBoolean running=new AtomicBoolean(true);final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(96);volatile Socket s;volatile boolean granted,ready;volatile String failure="";
        public Client(Listener l){listener=l;}
        public void start(SocketFactory factory,InetAddress ip,int port,String code,String name){thread("grid-lan-connect",()->{try{byte[] master=key(code);Socket x=factory.create();s=x;if(!running.get())throw new IOException("Closed");x.connect(new InetSocketAddress(ip,port),5000);Channel ch=new Channel(x,master,false);ch.send(packet(HELLO,utf(clean(name))));byte[] w=ch.read();if(w[0]!=WELCOME)throw new IOException("Handshake failed");if(!running.get())return;ready=true;x.setSoTimeout(12000);listener.connected();thread("grid-lan-send",()->{try{long next=System.nanoTime();while(running.get()){if(System.nanoTime()>=next){ch.send(packet(PING,new byte[0]));next=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);}byte[] b=queue.poll(200,TimeUnit.MILLISECONDS);if(b!=null)ch.send(b);}}catch(Exception e){fail("Потеряно соединение");}});
            while(running.get()){byte[] b=ch.read();switch(b[0]){case USERS:listener.users(str(payload(b)));break;case FLOOR:if(b.length<2)throw new IOException("Bad floor");granted=b[1]==1;listener.floor(granted,str(Arrays.copyOfRange(b,2,b.length)));break;case AUDIO:if(b.length==PCM_BYTES+1&&!granted)listener.audio(payload(b));break;case BUSY:listener.busy();break;case PONG:break;default:throw new IOException("Invalid packet");}}
        }catch(Exception e){if(running.get())failure=ready?"Соединение потеряно":"Не удалось подключиться: проверьте IP, код и Wi-Fi";}finally{ready=false;granted=false;running.set(false);GridLocalLink.close(s);listener.closed(failure);}});}
        void enqueue(byte[] b){if(running.get()&&ready&&!queue.offer(b))fail("Сеть перегружена");}
        public void take(){enqueue(packet(TAKE,new byte[0]));}
        public void release(){granted=false;queue.removeIf(p->p[0]==AUDIO);enqueue(packet(RELEASE,new byte[0]));}
        public void audio(byte[] b){if(granted&&b.length==PCM_BYTES)enqueue(packet(AUDIO,b));}
        void fail(String why){failure=why;close();}
        public void close(){running.set(false);ready=false;granted=false;GridLocalLink.close(s);}
    }
}
