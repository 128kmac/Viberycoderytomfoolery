/*
 * Decompiled with CFR 0.152.
 */
package GraphServer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class Connection {
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private volatile long lastReceivedTime;
    private volatile long lastSentTime;
    private static final int SEND_QUEUE_CAPACITY = 64;
    private final BlockingQueue<String> sendQueue = new LinkedBlockingQueue<String>(64);
    private volatile boolean writerRunning = true;
    private final Thread writerThread;
    private static final int MAX_MESSAGE_LENGTH = 8192;

    public Connection(String string, int n) throws IOException {
        InetSocketAddress inetSocketAddress = new InetSocketAddress(string, n);
        this.socket = new Socket();
        this.socket.connect(inetSocketAddress, 10000);
        this.socket.setSoTimeout(5000);
        this.out = new PrintWriter(this.socket.getOutputStream(), true);
        this.in = new BufferedReader(new InputStreamReader(this.socket.getInputStream()));
        this.lastReceivedTime = System.currentTimeMillis();
        this.lastSentTime = System.currentTimeMillis();
        this.writerThread = this.startWriter();
    }

    public Connection(Socket socket) throws IOException {
        this.socket = socket;
        socket.setSoTimeout(5000);
        this.out = new PrintWriter(socket.getOutputStream(), true);
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.lastReceivedTime = System.currentTimeMillis();
        this.lastSentTime = System.currentTimeMillis();
        this.writerThread = this.startWriter();
    }

    private Thread startWriter() {
        Thread thread = new Thread(() -> {
            try {
                while (this.writerRunning) {
                    String string = this.sendQueue.poll(1L, TimeUnit.SECONDS);
                    if (string == null) continue;
                    this.out.println(string);
                    this.lastSentTime = System.currentTimeMillis();
                }
            }
            catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
            }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    public void close() throws IOException {
        this.writerRunning = false;
        this.writerThread.interrupt();
        this.socket.close();
    }

    public String getIpAddress() {
        return this.socket.getInetAddress().getHostAddress();
    }

    public long getLastSentTime() {
        return this.lastSentTime;
    }

    public long getLastReceivedTime() {
        return this.lastReceivedTime;
    }

    public void sendMessage(String string) {
        this.sendQueue.offer(string);
    }

    public String readMessage() throws IOException {
        int n;
        StringBuilder stringBuilder = new StringBuilder();
        while ((n = this.in.read()) != -1 && n != 10) {
            if (n == 13) continue;
            if (stringBuilder.length() >= 8192) {
                throw new IOException("Message exceeds maximum length");
            }
            stringBuilder.append((char)n);
        }
        if (stringBuilder.length() == 0 && n == -1) {
            return null;
        }
        this.lastReceivedTime = System.currentTimeMillis();
        return stringBuilder.toString();
    }
}

