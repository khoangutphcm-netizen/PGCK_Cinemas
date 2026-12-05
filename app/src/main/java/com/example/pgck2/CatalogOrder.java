package com.example.pgck2;
import java.util.*;
final class CatalogOrder {
    static void newestFirst(List<Video> movies) {
        movies.sort(Comparator.comparingLong(CatalogOrder::time).reversed()
                .thenComparing(v -> CatalogSearch.normalize(v.getTitle()))
                .thenComparing(v -> v.getId() == null ? "" : v.getId()));
    }
    private static long time(Video v) {
        Date date = v.getUpdatedAt() == null ? v.getCreatedAt() : v.getUpdatedAt();
        return date == null ? Long.MIN_VALUE : date.getTime();
    }
}
