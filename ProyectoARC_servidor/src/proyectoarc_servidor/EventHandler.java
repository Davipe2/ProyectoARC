package proyectoarc_servidor;

import java.util.ArrayList;
import java.util.List;

public final class EventHandler {

    private static final int DEFAULT_CAPACITY = 500;

    private static String[] buffer = new String[DEFAULT_CAPACITY];
    private static int nextIndex = 0;
    private static int count = 0;
    private static boolean udpFiltering = false;

    private EventHandler() {}

    public static synchronized void append(String message) {
        if (message == null) {
            return;
        }
        buffer[nextIndex] = message;
        nextIndex = (nextIndex + 1) % buffer.length;
        if (count < buffer.length) {
            count++;
        }
    }

    public static synchronized List<String> readAll() {
        return read(count);
    }

    public static synchronized List<String> read(int maxItems) {
        List<String> result = new ArrayList<>();
        if (count == 0 || maxItems <= 0) {
            return result;
        }
        int toReturn = Math.min(maxItems, count);
        int start = (nextIndex - count + buffer.length) % buffer.length;
        int skip = count - toReturn;

        for (int i = skip; i < count; i++) {
            int idx = (start + i) % buffer.length;
            result.add(buffer[idx]);
        }
        return result;
    }

    public static synchronized List<String> filter(String query) {
        return filter(query, count);
    }

    public static synchronized List<String> filter(String query, int maxItems) {
        List<String> result = new ArrayList<>();
        if (count == 0 || maxItems <= 0) {
            return result;
        }
        String needle = (query == null) ? "" : query;
        int start = (nextIndex - count + buffer.length) % buffer.length;

        for (int i = 0; i < count && result.size() < maxItems; i++) {
            int idx = (start + i) % buffer.length;
            String entry = buffer[idx];
            if (needle.isEmpty() || entry.contains(needle)) {
                result.add(entry);
            }
        }
        return result;
    }

    public static synchronized boolean getUDPFiltering() {
        return udpFiltering;
    }

    public static synchronized void clear() {
        buffer = new String[buffer.length];
        nextIndex = 0;
        count = 0;
    }
}