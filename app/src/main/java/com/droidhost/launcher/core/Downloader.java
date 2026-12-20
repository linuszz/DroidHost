package com.droidhost.launcher.core;

import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public final class Downloader {
    private static final String TAG = "Downloader";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int STALL_TIMEOUT_MS = 15_000;
    private static final int HTTP_RANGE_NOT_SATISFIABLE = 416;

    /** Files at least this large download in parallel ranges when the server offers them. */
    private static final long PARALLEL_MIN_BYTES = 8L * 1024 * 1024;
    /** One range request of a parallel download; a dropped range is fetched again from its start. */
    private static final long PARALLEL_CHUNK_BYTES = 4L * 1024 * 1024;
    private static final int PARALLEL_WORKERS = 4;
    /** How much of each candidate source is read to rank them before a parallel download. */
    private static final long SAMPLE_BYTES = 512L * 1024;
    private static final int SAMPLE_TIMEOUT_MS = 8_000;
    private static final int PROBE_TIMEOUT_MS = 6_000;

    private static final int CHUNK_DONE = 0;
    private static final int CHUNK_FAILED = 1;
    private static final int CHUNK_CANCELLED = 2;
    private static final int CHUNK_STALE = 3;

    private static final java.util.concurrent.ExecutorService CANCEL_EXECUTOR =
            java.util.concurrent.Executors.newCachedThreadPool(r -> {
                Thread thread = new Thread(r, "download-cancel");
                thread.setDaemon(true);
                return thread;
            });

    private static final ThreadLocal<String> LAST_FAILURE = new ThreadLocal<>();

    private Downloader() {}

    public static String lastFailure() {
        return LAST_FAILURE.get();
    }

    private static void failed(String url, String reason) {
        String host;
        try { host = new java.net.URI(url).getHost(); } catch (java.net.URISyntaxException e) { host = null; }
        String entry = (host == null ? url : host) + ": " + reason;
        String earlier = LAST_FAILURE.get();
        LAST_FAILURE.set(earlier == null ? entry : earlier + "; " + entry);
    }

    private static String describe(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    public static final class Cancellation implements java.util.function.BooleanSupplier {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        // A parallel download keeps up to PARALLEL_WORKERS connections and streams open at once.
        private final Set<HttpURLConnection> connections = Collections.newSetFromMap(new ConcurrentHashMap<HttpURLConnection, Boolean>());
        private final Set<InputStream> inputs = Collections.newSetFromMap(new ConcurrentHashMap<InputStream, Boolean>());
        private final java.util.function.BooleanSupplier external;

        public Cancellation() { this(null); }
        public Cancellation(java.util.function.BooleanSupplier external) { this.external = external; }

        public void cancel() {
            cancelled.set(true);
            for (HttpURLConnection active : connections) disconnectAsync(active);
            for (InputStream active : inputs) closeAsync(active);
        }

        private static void disconnectAsync(HttpURLConnection active) {
            CANCEL_EXECUTOR.execute(() -> {
                try { active.disconnect(); } catch (RuntimeException ignored) { }
            });
        }

        private static void closeAsync(InputStream active) {
            CANCEL_EXECUTOR.execute(() -> {
                try { active.close(); } catch (IOException | IllegalStateException ignored) { }
            });
        }

        @Override public boolean getAsBoolean() {
            return cancelled.get() || (external != null && external.getAsBoolean());
        }

        private void attach(HttpURLConnection active) {
            connections.add(active);
            if (getAsBoolean()) disconnectAsync(active);
        }

        private void detach(HttpURLConnection active) { connections.remove(active); }

        private void attach(InputStream active) {
            inputs.add(active);
            if (getAsBoolean()) closeAsync(active);
        }

        private void detach(InputStream active) { inputs.remove(active); }
    }

    public static String downloadString(String url) {
        return downloadString(url, null);
    }

    public static String downloadString(String url, java.util.function.BooleanSupplier cancelled) {
        List<String> sources = DownloadSource.INSTANCE.candidates(url);
        LAST_FAILURE.remove();
        for (int i = 0; i < sources.size(); i++) {
            if (isCancelled(cancelled)) return null;
            if (i > 0) Log.i(TAG, "retrying " + url + " via " + sources.get(i));
            Fetch fetch = fetch(sources.get(i), cancelled);
            if (isCancelled(cancelled)) return null;
            if (fetch.body != null) {
                LAST_FAILURE.remove();
                DownloadSource.INSTANCE.succeeded(sources.get(i));
                return fetch.body;
            }
            if (fetch.fatal && sources.get(i).equals(url)) return null;
        }
        DownloadSource.INSTANCE.failed();
        return null;
    }

    public static String downloadDirect(String url) {
        LAST_FAILURE.remove();
        return fetch(url).body;
    }

    public static boolean downloadFile(String url, File destination, boolean resume,
                                       java.util.function.Consumer<Float> progress) {
        return downloadFile(url, destination, resume, null, progress);
    }

    public static boolean downloadFile(String url, File destination, boolean resume, String expectedSha256,
                                       java.util.function.Consumer<Float> progress) {
        return downloadFile(url, destination, resume, expectedSha256, null, progress);
    }

    public static boolean downloadFile(String url, File destination, boolean resume, String expectedSha256,
                                       java.util.function.BooleanSupplier cancelled,
                                       java.util.function.Consumer<Float> progress) {
        if (expectedSha256 != null && !expectedSha256.matches("(?i)[0-9a-f]{64}"))
            throw new IllegalArgumentException("Expected SHA-256 must be 64 hex characters");
        return downloadCandidates(url, sources(url, expectedSha256), destination, resume, expectedSha256, cancelled, progress);
    }

    static List<String> sources(String url, String expectedSha256) {
        return expectedSha256 == null ? java.util.Collections.singletonList(url) : DownloadSource.INSTANCE.candidates(url);
    }

    static boolean downloadCandidates(String original, List<String> sources, File destination, boolean resume,
                                      String expectedSha256, java.util.function.Consumer<Float> progress) {
        return downloadCandidates(original, sources, destination, resume, expectedSha256, null, progress);
    }

    static boolean downloadCandidates(String original, List<String> sources, File destination, boolean resume,
                                      String expectedSha256, java.util.function.BooleanSupplier cancelled,
                                      java.util.function.Consumer<Float> progress) {
        Identity identity = loadIdentity(destination, resume, expectedSha256);
        LAST_FAILURE.remove();
        boolean parallelAllowed = expectedSha256 != null;
        if (identity.chunked) {
            Parallel state = parallelAttempt(original, sources, destination, identity, expectedSha256, cancelled, progress, false);
            if (state == Parallel.DONE) return true;
            if (state == Parallel.FAILED || state == Parallel.CANCELLED) return false;
            parallelAllowed = false;
            identity = new Identity();
        }
        if (parallelAllowed && identity.etag == null) {
            Probe probe = probeParallel(sources, cancelled);
            if (probe != null) {
                identity.chunked = true;
                identity.total = probe.total;
                identity.etag = probe.etag;
                identity.source = probe.source;
                Parallel state = parallelAttempt(original, sources, destination, identity, expectedSha256, cancelled, progress, true);
                if (state == Parallel.DONE) return true;
                if (state == Parallel.FAILED || state == Parallel.CANCELLED) return false;
                identity = new Identity();
            }
        }
        LAST_FAILURE.remove();
        for (int i = 0; i < sources.size(); i++) {
            String source = sources.get(i);
            if (isCancelled(cancelled)) return false;
            if (i > 0) Log.i(TAG, "retrying " + original + " via " + source);
            Outcome outcome = attempt(source, destination, resume, identity, expectedSha256, cancelled, progress);
            if (outcome == Outcome.CANCELLED) return false;
            if (outcome == Outcome.DONE) {
                if (expectedSha256 != null) {
                    String actualSha256 = Hashes.sha256(destination);
                    if (isCancelled(cancelled)) return false;
                    if (!expectedSha256.equalsIgnoreCase(actualSha256)) {
                        Log.w(TAG, "checksum mismatch from " + source + "; trying another source");
                        failed(source, "checksum mismatch");
                        if (!discardPartial(destination, identity)) return false;
                        continue;
                    }
                }
                if (isCancelled(cancelled)) return false;
                resumeFile(destination).delete();
                journalFile(destination).delete();
                LAST_FAILURE.remove();
                DownloadSource.INSTANCE.succeeded(source);
                if (progress != null) progress.accept(1f);
                return true;
            }
            if (outcome == Outcome.FATAL && source.equals(original)) return false;
        }
        DownloadSource.INSTANCE.failed();
        return false;
    }

    private enum Outcome { DONE, RETRY, FATAL, CANCELLED }

    private enum Parallel { DONE, FAILED, CANCELLED, RETRY }

    private static boolean isCancelled(java.util.function.BooleanSupplier cancelled) {
        return cancelled != null && cancelled.getAsBoolean();
    }

    private static final class Identity {
        private String source;
        private String etag;
        private boolean chunked;
        private long total = -1;
    }

    private static final class Probe {
        final String source;
        final String etag;
        final long total;

        Probe(String source, String etag, long total) {
            this.source = source;
            this.etag = etag;
            this.total = total;
        }
    }

    private static File resumeFile(File dest) {
        return new File(dest.getPath() + ".resume.properties");
    }

    /** Completed range indices of a parallel download, one per line, kept beside the target. */
    private static File journalFile(File dest) {
        return new File(dest.getPath() + ".chunks");
    }

    private static boolean strongETag(String value) {
        return value != null && !value.isEmpty() && !value.startsWith("W/");
    }

    private static Identity loadIdentity(File dest, boolean resume, String expectedSha256) {
        Identity identity = new Identity();
        File marker = resumeFile(dest);
        if (!resume || !marker.isFile()) {
            marker.delete();
            journalFile(dest).delete();
            return identity;
        }
        try (FileInputStream in = new FileInputStream(marker)) {
            Properties p = new Properties();
            p.load(in);
            String source = p.getProperty("source");
            String etag = p.getProperty("etag");
            String expected = p.getProperty("sha256", "");
            boolean chunked = "true".equals(p.getProperty("chunked"));
            long total = -1;
            try { total = Long.parseLong(p.getProperty("total", "-1")); } catch (NumberFormatException ignored) { }
            boolean sameSha = expected.equals(expectedSha256 == null ? "" : expectedSha256.toLowerCase(Locale.ROOT));
            if (source != null && source.startsWith("http") && strongETag(etag) && sameSha) {
                if (chunked) {
                    if (total > 0 && dest.isFile() && dest.length() == total) {
                        identity.source = source;
                        identity.etag = etag;
                        identity.chunked = true;
                        identity.total = total;
                        return identity;
                    }
                } else if (dest.isFile() && dest.length() > 0) {
                    identity.source = source;
                    identity.etag = etag;
                    return identity;
                }
            }
        } catch (IOException e) {
        }
        if (!discardPartial(dest, identity)) Log.w(TAG, "could not discard unidentified partial " + dest);
        return identity;
    }

    private static boolean discardPartial(File dest, Identity identity) {
        identity.source = null;
        identity.etag = null;
        identity.chunked = false;
        identity.total = -1;
        File marker = resumeFile(dest);
        File journal = journalFile(dest);
        return (!dest.exists() || dest.delete()) && (!marker.exists() || marker.delete()) && (!journal.exists() || journal.delete());
    }

    private static void saveIdentity(File dest, Identity identity, String expectedSha256) {
        File marker = resumeFile(dest);
        if (!strongETag(identity.etag)) {
            marker.delete();
            return;
        }
        Properties p = new Properties();
        p.setProperty("source", identity.source == null ? "" : identity.source);
        p.setProperty("etag", identity.etag);
        p.setProperty("sha256", expectedSha256 == null ? "" : expectedSha256.toLowerCase(Locale.ROOT));
        if (identity.chunked) {
            p.setProperty("chunked", "true");
            p.setProperty("total", Long.toString(identity.total));
        }
        try (FileOutputStream out = new FileOutputStream(marker)) {
            p.store(out, "DroidHost partial download validator");
        } catch (IOException e) {
            marker.delete();
            Log.w(TAG, "cannot persist download validator", e);
        }
    }

    /**
     * Asks the first source that answers whether the asset is big enough, has a strong validator
     * and offers ranges. A source that ignores Range is skipped in favour of the next one.
     */
    private static Probe probeParallel(List<String> sources, java.util.function.BooleanSupplier cancelled) {
        for (String source : sources) {
            if (isCancelled(cancelled)) return null;
            HttpURLConnection connection = null;
            try {
                connection = open(source, PROBE_TIMEOUT_MS, PROBE_TIMEOUT_MS);
                if (cancelled instanceof Cancellation) ((Cancellation) cancelled).attach(connection);
                connection.setRequestProperty("Range", "bytes=0-0");
                int code = connection.getResponseCode();
                if (code != HttpURLConnection.HTTP_PARTIAL) continue;
                String etag = connection.getHeaderField("ETag");
                long total = rangeTotal(connection.getHeaderField("Content-Range"));
                if (total >= PARALLEL_MIN_BYTES && strongETag(etag)) return new Probe(source, etag, total);
                return null;
            } catch (Exception e) {
                if (isCancelled(cancelled)) return null;
                Log.w(TAG, "range probe " + source, e);
            } finally {
                if (connection != null) {
                    if (cancelled instanceof Cancellation) ((Cancellation) cancelled).detach(connection);
                    connection.disconnect();
                }
            }
        }
        return null;
    }

    private static Parallel parallelAttempt(String original, List<String> sources, File destination, Identity identity,
                                            String expectedSha256, java.util.function.BooleanSupplier cancelled,
                                            java.util.function.Consumer<Float> progress, boolean fresh) {
        long total = identity.total;
        if (total < PARALLEL_MIN_BYTES || !strongETag(identity.etag)) return Parallel.FAILED;
        int chunks = (int) ((total + PARALLEL_CHUNK_BYTES - 1) / PARALLEL_CHUNK_BYTES);
        File journal = journalFile(destination);
        Set<Integer> done = fresh ? new HashSet<Integer>() : readJournal(journal, chunks);
        long already = 0;
        for (int idx : done) already += chunkLength(idx, total);

        try {
            File parent = destination.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("cannot create " + parent);
            RandomAccessFile raf = new RandomAccessFile(destination, "rw");
            try {
                if (raf.length() != total) raf.setLength(total);
            } finally {
                raf.close();
            }
        } catch (IOException e) {
            Log.w(TAG, "cannot prepare " + destination + " for a parallel download", e);
            failed(original, describe(e));
            return Parallel.FAILED;
        }

        identity.chunked = true;
        identity.total = total;
        if (identity.source == null) identity.source = original;
        saveIdentity(destination, identity, expectedSha256);

        List<String> order = fresh ? sampleSources(sources, cancelled) : sources;
        if (order.isEmpty()) order = sources;
        if (isCancelled(cancelled)) return Parallel.CANCELLED;

        FileOutputStream journalOut;
        try {
            journalOut = new FileOutputStream(journal, !fresh);
        } catch (IOException e) {
            Log.w(TAG, "cannot open the chunk journal " + journal, e);
            failed(original, describe(e));
            return Parallel.FAILED;
        }

        final List<String> chunkSources = order;
        final int chunkCount = chunks;
        final AtomicInteger next = new AtomicInteger(0);
        final AtomicBoolean stop = new AtomicBoolean(false);
        final AtomicBoolean stale = new AtomicBoolean(false);
        final AtomicBoolean broken = new AtomicBoolean(false);
        final AtomicLong transferred = new AtomicLong(already);
        final AtomicReference<String> firstFailure = new AtomicReference<>(null);
        final Object journalLock = new Object();
        final AtomicInteger running = new AtomicInteger(0);
        List<Thread> workers = new ArrayList<>();
        try {
            for (int w = 0; w < PARALLEL_WORKERS; w++) {
                Thread worker = new Thread(() -> {
                    try {
                        while (!stop.get() && !isCancelled(cancelled)) {
                            int idx = next.getAndIncrement();
                            if (idx >= chunkCount) return;
                            if (done.contains(idx)) continue;
                            int result = fetchChunk(idx, chunkSources, destination, identity, transferred, cancelled, stop, firstFailure);
                            if (result == CHUNK_DONE) {
                                synchronized (journalLock) {
                                    try {
                                        journalOut.write((idx + "\n").getBytes(StandardCharsets.US_ASCII));
                                        journalOut.flush();
                                    } catch (IOException e) {
                                        Log.w(TAG, "cannot record chunk " + idx, e);
                                        firstFailure.compareAndSet(null, describe(e));
                                        broken.set(true);
                                        stop.set(true);
                                        return;
                                    }
                                }
                            } else if (result == CHUNK_STALE) {
                                stale.set(true);
                                stop.set(true);
                                return;
                            } else if (result == CHUNK_CANCELLED) {
                                stop.set(true);
                                return;
                            } else {
                                broken.set(true);
                                stop.set(true);
                                return;
                            }
                        }
                    } finally {
                        running.decrementAndGet();
                    }
                }, "download-chunk-" + w);
                worker.setDaemon(true);
                running.incrementAndGet();
                workers.add(worker);
                worker.start();
            }
            if (progress != null) progress.accept(already > 0 ? (float) (already / (double) total) : 0f);
            while (running.get() > 0) {
                if (isCancelled(cancelled)) stop.set(true);
                if (progress != null) {
                    long written = transferred.get();
                    progress.accept(written >= total ? 1f : (float) (written / (double) total));
                }
                if (running.get() <= 0) break;
                try {
                    Thread.sleep(150);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    stop.set(true);
                    break;
                }
            }
            for (Thread worker : workers) {
                try {
                    worker.join(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        } finally {
            try { journalOut.close(); } catch (IOException ignored) { }
        }

        if (stale.get()) {
            Log.w(TAG, "the asset changed while it was downloading: " + original);
            discardPartial(destination, identity);
            return Parallel.RETRY;
        }
        if (isCancelled(cancelled)) return Parallel.CANCELLED;
        if (broken.get()) {
            String why = firstFailure.get();
            failed(original, why == null ? "a range could not be fetched" : why);
            return Parallel.FAILED;
        }
        Set<Integer> complete = readJournal(journal, chunks);
        if (complete.size() < chunks) {
            failed(original, "the parallel download stopped short");
            return Parallel.FAILED;
        }
        if (expectedSha256 != null) {
            if (isCancelled(cancelled)) return Parallel.CANCELLED;
            String actual = Hashes.sha256(destination);
            if (!expectedSha256.equalsIgnoreCase(actual)) {
                Log.w(TAG, "checksum mismatch after the parallel download of " + original);
                failed(original, "checksum mismatch");
                discardPartial(destination, identity);
                return Parallel.RETRY;
            }
        }
        journal.delete();
        resumeFile(destination).delete();
        LAST_FAILURE.remove();
        if (progress != null) progress.accept(1f);
        return Parallel.DONE;
    }

    /** Reads as much of [source] as [SAMPLE_BYTES] to rank it against the other candidates. */
    private static List<String> sampleSources(List<String> sources, java.util.function.BooleanSupplier cancelled) {
        if (sources.size() < 2) return sources;
        final ConcurrentHashMap<String, Long> measured = new ConcurrentHashMap<>();
        List<Thread> threads = new ArrayList<>();
        for (final String source : sources) {
            Thread thread = new Thread(() -> {
                long bps = sampleThroughput(source, cancelled);
                measured.put(source, bps);
                if (isCancelled(cancelled)) return;
                if (bps > 0) DownloadSource.INSTANCE.recordRate(source, bps);
                else DownloadSource.INSTANCE.failedSource(source);
            }, "download-sample");
            thread.setDaemon(true);
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) {
            try {
                thread.join(SAMPLE_TIMEOUT_MS + 3000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        List<String> ordered = new ArrayList<>(sources);
        Collections.sort(ordered, (a, b) -> Long.compare(
                measured.containsKey(b) ? measured.get(b) : 0L,
                measured.containsKey(a) ? measured.get(a) : 0L));
        return ordered;
    }

    private static long sampleThroughput(String source, java.util.function.BooleanSupplier cancelled) {
        HttpURLConnection connection = null;
        InputStream input = null;
        long got = 0;
        long started = 0;
        try {
            connection = open(source, SAMPLE_TIMEOUT_MS, SAMPLE_TIMEOUT_MS);
            if (cancelled instanceof Cancellation) ((Cancellation) cancelled).attach(connection);
            connection.setRequestProperty("Range", "bytes=0-" + (SAMPLE_BYTES - 1));
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_PARTIAL && code != HttpURLConnection.HTTP_OK) return 0L;
            started = System.nanoTime();
            input = new BufferedInputStream(connection.getInputStream(), 1 << 16);
            if (cancelled instanceof Cancellation) ((Cancellation) cancelled).attach(input);
            byte[] buffer = new byte[1 << 16];
            while (got < SAMPLE_BYTES) {
                int want = (int) Math.min(buffer.length, SAMPLE_BYTES - got);
                int read = input.read(buffer, 0, want);
                if (read <= 0) break;
                got += read;
                if (isCancelled(cancelled)) return 0L;
            }
        } catch (Exception e) {
            if (got <= 0) return 0L;
        } finally {
            if (input != null) {
                if (cancelled instanceof Cancellation) ((Cancellation) cancelled).detach(input);
                try { input.close(); } catch (IOException ignored) { }
            }
            if (connection != null) {
                if (cancelled instanceof Cancellation) ((Cancellation) cancelled).detach(connection);
                connection.disconnect();
            }
        }
        long elapsed = System.nanoTime() - started;
        if (got <= 0 || elapsed <= 0) return 0L;
        return got * 1_000_000_000L / elapsed;
    }

    private static long chunkLength(int idx, long total) {
        long start = (long) idx * PARALLEL_CHUNK_BYTES;
        return Math.min(start + PARALLEL_CHUNK_BYTES, total) - start;
    }

    private static Set<Integer> readJournal(File journal, int chunks) {
        Set<Integer> done = new HashSet<>();
        if (!journal.isFile()) return done;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(journal), StandardCharsets.US_ASCII))) {
            String line;
            while ((line = reader.readLine()) != null) {
                try {
                    int idx = Integer.parseInt(line.trim());
                    if (idx >= 0 && idx < chunks) done.add(idx);
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (IOException e) {
        }
        return done;
    }

    private static int fetchChunk(int idx, List<String> sources, File destination, Identity identity,
                                  AtomicLong transferred, java.util.function.BooleanSupplier cancelled,
                                  AtomicBoolean stop, AtomicReference<String> firstFailure) {
        long start = (long) idx * PARALLEL_CHUNK_BYTES;
        long end = Math.min(start + PARALLEL_CHUNK_BYTES, identity.total) - 1;
        long expected = end - start + 1;
        long have = 0;
        int misses = 0;
        int attempts = 0;
        int maxMisses = Math.max(4, sources.size() * 3);
        // One source is ranked fastest by the sample; every range starts there and only a miss
        // moves on to the next candidate.
        int cursor = 0;
        while (!stop.get() && misses < maxMisses && attempts < 512) {
            if (isCancelled(cancelled)) return CHUNK_CANCELLED;
            attempts++;
            String source = sources.get(cursor % sources.size());
            cursor++;
            HttpURLConnection connection = null;
            InputStream input = null;
            try {
                connection = open(source, STALL_TIMEOUT_MS);
                if (cancelled instanceof Cancellation) ((Cancellation) cancelled).attach(connection);
                long from = start + have;
                connection.setRequestProperty("Range", "bytes=" + from + "-" + end);
                int code = connection.getResponseCode();
                String etag = connection.getHeaderField("ETag");
                if (strongETag(etag) && !etag.equals(identity.etag)) {
                    failOnce(firstFailure, source, "the validator changed");
                    return CHUNK_STALE;
                }
                if (code != HttpURLConnection.HTTP_PARTIAL) {
                    Log.w(TAG, "chunk " + idx + " " + source + " -> HTTP " + code);
                    failed(source, "HTTP " + code);
                    failOnce(firstFailure, source, "HTTP " + code);
                    misses++;
                    continue;
                }
                if (!strongETag(etag)) {
                    failOnce(firstFailure, source, "no strong ETag");
                    misses++;
                    continue;
                }
                if (!chunkRangeMatches(connection.getHeaderField("Content-Range"), from, end, identity.total)) {
                    failOnce(firstFailure, source, "content-range mismatch");
                    misses++;
                    continue;
                }
                long started = System.nanoTime();
                long got = 0;
                input = new BufferedInputStream(connection.getInputStream(), 1 << 16);
                if (cancelled instanceof Cancellation) ((Cancellation) cancelled).attach(input);
                RandomAccessFile out = new RandomAccessFile(destination, "rw");
                try {
                    out.seek(from);
                    byte[] buffer = new byte[1 << 16];
                    long remaining = expected - have;
                    while (remaining > 0) {
                        int want = (int) Math.min(buffer.length, remaining);
                        int read = input.read(buffer, 0, want);
                        if (read <= 0) break;
                        out.write(buffer, 0, read);
                        got += read;
                        remaining -= read;
                        transferred.addAndGet(read);
                        if (isCancelled(cancelled)) return CHUNK_CANCELLED;
                        if (stop.get()) return CHUNK_FAILED;
                    }
                } finally {
                    try { out.close(); } catch (IOException ignored) { }
                }
                long elapsed = System.nanoTime() - started;
                if (got > 0) DownloadSource.INSTANCE.record(source, got, elapsed);
                have += got;
                if (have >= expected) return CHUNK_DONE;
                failed(source, "connection closed after " + have + " of " + expected + " bytes");
                if (got == 0) {
                    failOnce(firstFailure, source, "connection closed");
                    misses++;
                }
            } catch (Exception e) {
                if (isCancelled(cancelled)) return CHUNK_CANCELLED;
                if (stop.get()) return CHUNK_FAILED;
                Log.w(TAG, "chunk " + idx + " " + source, e);
                failed(source, describe(e));
                failOnce(firstFailure, source, describe(e));
                misses++;
            } finally {
                if (input != null) {
                    if (cancelled instanceof Cancellation) ((Cancellation) cancelled).detach(input);
                    try { input.close(); } catch (IOException ignored) { }
                }
                if (connection != null) {
                    if (cancelled instanceof Cancellation) ((Cancellation) cancelled).detach(connection);
                    connection.disconnect();
                }
            }
        }
        return CHUNK_FAILED;
    }

    private static void failOnce(AtomicReference<String> firstFailure, String source, String reason) {
        String host;
        try { host = new java.net.URI(source).getHost(); } catch (java.net.URISyntaxException e) { host = null; }
        firstFailure.compareAndSet(null, (host == null ? source : host) + ": " + reason);
    }

    static boolean chunkRangeMatches(String contentRange, long from, long end, long total) {
        if (contentRange == null) return false;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*bytes\\s+(\\d+)-(\\d+)/(\\d+)\\s*$").matcher(contentRange);
        return m.matches()
                && Long.parseLong(m.group(1)) == from
                && Long.parseLong(m.group(2)) >= end
                && Long.parseLong(m.group(3)) == total;
    }

    private static Outcome attempt(String url, File destination, boolean resume, Identity identity,
                                   String expectedSha256, java.util.function.BooleanSupplier cancelled,
                                   java.util.function.Consumer<Float> progress) {
        if (isCancelled(cancelled)) return Outcome.CANCELLED;
        HttpURLConnection connection = null;
        long have = resume && destination.isFile() ? destination.length() : 0;
        try {
            // A different source may continue a partial when it proves the same strong validator:
            // GitHub and the mirrors answer with the same ETag for the same asset.
            if (have > 0 && !strongETag(identity.etag)) {
                if (!discardPartial(destination, identity)) return Outcome.RETRY;
                have = 0;
            }
            connection = open(url, STALL_TIMEOUT_MS);
            if (cancelled instanceof Cancellation) ((Cancellation) cancelled).attach(connection);
            if (have > 0) {
                connection.setRequestProperty("Range", "bytes=" + have + "-");
                connection.setRequestProperty("If-Range", identity.etag);
            }
            int code = connection.getResponseCode();
            if (have > 0 && code == HTTP_RANGE_NOT_SATISFIABLE) {
                connection.disconnect();
                if (!discardPartial(destination, identity)) return Outcome.RETRY;
                return attempt(url, destination, false, identity, expectedSha256, cancelled, progress);
            }
            if (code / 100 != 2) {
                Log.w(TAG, url + " -> HTTP " + code);
                failed(url, "HTTP " + code);
                return code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE
                        ? Outcome.FATAL : Outcome.RETRY;
            }
            boolean appending = code == HttpURLConnection.HTTP_PARTIAL;
            if (appending && !rangeStartsAt(connection.getHeaderField("Content-Range"), have)) {
                connection.disconnect();
                if (!discardPartial(destination, identity)) return Outcome.RETRY;
                return attempt(url, destination, false, identity, expectedSha256, cancelled, progress);
            }
            String etag = connection.getHeaderField("ETag");
            if (have > 0 && appending && (!strongETag(etag) || !etag.equals(identity.etag))) {
                connection.disconnect();
                if (!discardPartial(destination, identity)) return Outcome.RETRY;
                return attempt(url, destination, false, identity, expectedSha256, cancelled, progress);
            }
            if (!appending && have > 0) {
                if (!discardPartial(destination, identity)) return Outcome.RETRY;
                have = 0;
            }
            if (!appending) have = 0;
            long length = connection.getContentLengthLong();
            long total = appending ? rangeTotal(connection.getHeaderField("Content-Range")) : -1;
            if (total < 0) total = length < 0 ? -1 : length + have;
            File parent = destination.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            identity.source = url;
            identity.etag = strongETag(etag) ? etag : null;
            saveIdentity(destination, identity, expectedSha256);
            long written = have;
            long bodyBytes = 0;
            long bodyStarted = System.nanoTime();
            InputStream input = connection.getInputStream();
            if (cancelled instanceof Cancellation) ((Cancellation) cancelled).attach(input);
            try (InputStream in = new BufferedInputStream(input, 1 << 16);
                 OutputStream out = new FileOutputStream(destination, appending)) {
                byte[] buffer = new byte[1 << 16];
                long lastReport = 0;
                for (int read = in.read(buffer); read > 0; read = in.read(buffer)) {
                    out.write(buffer, 0, read);
                    written += read;
                    bodyBytes += read;
                    if (isCancelled(cancelled)) return Outcome.CANCELLED;
                    if (progress != null && written - lastReport > (1 << 20)) {
                        lastReport = written;
                        progress.accept(total > 0 ? written / (float) total : -1f);
                    }
                }
            } finally {
                if (cancelled instanceof Cancellation) ((Cancellation) cancelled).detach(input);
            }
            if (isCancelled(cancelled)) return Outcome.CANCELLED;
            if (total > 0 && written < total) {
                failed(url, "connection closed after " + written + " of " + total + " bytes");
                return Outcome.RETRY;
            }
            if (bodyBytes > 0) DownloadSource.INSTANCE.record(url, bodyBytes, System.nanoTime() - bodyStarted);
            return Outcome.DONE;
        } catch (Exception e) {
            if (isCancelled(cancelled)) return Outcome.CANCELLED;
            Log.w(TAG, "download " + url, e);
            failed(url, describe(e));
            return Outcome.RETRY;
        } finally {
            if (connection != null) {
                if (cancelled instanceof Cancellation) ((Cancellation) cancelled).detach(connection);
                connection.disconnect();
            }
        }
    }

    static boolean rangeStartsAt(String contentRange, long start) {
        if (contentRange == null) return false;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*bytes\\s+(\\d+)-\\d+/(?:\\d+|\\*)\\s*$").matcher(contentRange);
        return m.matches() && Long.parseLong(m.group(1)) == start;
    }

    static long rangeTotal(String contentRange) {
        if (contentRange == null) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*bytes\\s+\\d+-\\d+/(\\d+)\\s*$").matcher(contentRange);
        return m.matches() ? Long.parseLong(m.group(1)) : -1;
    }

    private static final class Fetch {
        final String body;
        final boolean fatal;

        Fetch(String body, boolean fatal) {
            this.body = body;
            this.fatal = fatal;
        }
    }

    private static Fetch fetch(String url) {
        return fetch(url, null);
    }

    private static Fetch fetch(String url, java.util.function.BooleanSupplier cancelled) {
        HttpURLConnection connection = null;
        Cancellation token = cancelled instanceof Cancellation ? (Cancellation) cancelled : null;
        try {
            connection = open(url, STALL_TIMEOUT_MS);
            if (token != null) token.attach(connection);
            int code = connection.getResponseCode();
            if (code / 100 != 2) {
                Log.w(TAG, url + " -> HTTP " + code);
                failed(url, "HTTP " + code);
                return new Fetch(null, code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE);
            }
            try (InputStream in = connection.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                FileUtils.copy(in, out);
                return new Fetch(new String(out.toByteArray(), StandardCharsets.UTF_8), false);
            }
        } catch (Exception e) {
            if (isCancelled(cancelled)) return new Fetch(null, false);
            Log.w(TAG, "GET " + url, e);
            failed(url, describe(e));
            return new Fetch(null, false);
        } finally {
            if (connection != null) {
                if (token != null) token.detach(connection);
                connection.disconnect();
            }
        }
    }

    private static HttpURLConnection open(String url, int readTimeoutMs) throws java.io.IOException {
        return open(url, readTimeoutMs, CONNECT_TIMEOUT_MS);
    }

    private static HttpURLConnection open(String url, int readTimeoutMs, int connectTimeoutMs) throws java.io.IOException {
        Proxy proxy = DownloadSource.INSTANCE.httpProxy();
        HttpURLConnection connection = (HttpURLConnection) (proxy != null
                ? new URL(url).openConnection(proxy) : new URL(url).openConnection());
        connection.setConnectTimeout(connectTimeoutMs);
        connection.setReadTimeout(readTimeoutMs);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "DroidHost-Android");
        return connection;
    }
}
