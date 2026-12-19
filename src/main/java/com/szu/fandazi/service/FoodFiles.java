package com.szu.fandazi.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

@Service
public class FoodFiles {
    public record Card(String kind, String photo) {}
    public record Review(long id, long userId, long dishId, int stars, String content,
                         String photos, long created, String state, String reason) {
        public Review withState(String next,String reason) {
            return new Review(id,userId,dishId,stars,content,photos,created,next,reason);
        }
    }
    public static class Data {
        public Map<Long,String> campusReasons = new HashMap<>();
        public Map<Long,Card> cards = new HashMap<>();
        public Map<Long,String> covers = new HashMap<>();
        public Map<Long,String> photos = new HashMap<>();
        public Set<Long> offline = new HashSet<>();
        public List<Review> reviews = new ArrayList<>();
    }

    private final Path file;
    private final ObjectMapper json;
    private volatile Data current;

    public FoodFiles(ObjectMapper json, @Value("${food.file:.local/food.json}") String location) throws IOException {
        this.json = json;
        file = Path.of(location).toAbsolutePath();
        current = Files.exists(file) ? json.readValue(file.toFile(),Data.class) : new Data();
    }

    public Data read() { return current; }

    // 写入成功后才发布新快照，读请求不会看到半写入的数据。
    public synchronized void update(Consumer<Data> change) {
        Data next = new Data();
        next.campusReasons.putAll(current.campusReasons);
        next.cards.putAll(current.cards);
        next.covers.putAll(current.covers);
        next.photos.putAll(current.photos);
        next.offline.addAll(current.offline);
        next.reviews.addAll(current.reviews);
        change.accept(next);
        try {
            Files.createDirectories(file.getParent());
            Path tmp = Files.createTempFile(file.getParent(),"food-", ".tmp");
            try {
                json.writeValue(tmp.toFile(),next);
                Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                current = next;
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
