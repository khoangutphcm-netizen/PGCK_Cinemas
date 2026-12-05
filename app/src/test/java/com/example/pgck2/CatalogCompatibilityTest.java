package com.example.pgck2;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.io.*;
public class CatalogCompatibilityTest {
    @Test public void legacyMovieBecomesEpisodeAndKeepsTracks() {
        Video v = new Video("Old", "", "https://example.com/movie.mp4");
        v.setPremium(true); v.getAudioTracks().add(new AudioTrackOption("Dub", "vi", "https://example.com/dub.mp3"));
        v.setSubtitleUrl("https://example.com/cc.vtt");
        assertTrue(v.isLegacyMovie()); assertEquals("", v.getTrailerUrl());
        assertEquals(1, v.getEpisodes().size()); assertEquals(v.getVideoUrl(), v.getEpisodes().get(0).getVideoUrl());
        assertEquals(1, v.getEpisodes().get(0).getAudioTracks().size());
        assertEquals(1, v.getEpisodes().get(0).getSubtitleTracks().size());
        assertTrue(v.isPremium());
    }
    @Test public void modernTrailerIsNotMigratedAndExplicitTrailerStaysTrailer() {
        Video v = new Video("New", "", "https://example.com/trailer.mp4"); v.setSchemaVersion(2);
        assertFalse(v.isLegacyMovie()); assertTrue(v.getEpisodes().isEmpty()); assertEquals(v.getVideoUrl(), v.getTrailerUrl());
        v.setSchemaVersion(0); v.setVideoType(Video.TYPE_TRAILER);
        assertFalse(v.isLegacyMovie()); assertTrue(v.getEpisodes().isEmpty());
    }
    @Test public void existingEpisodesTakePrecedence() {
        Video v = new Video("Movie", "", "https://example.com/trailer.mp4");
        v.getEpisodes(); v.setEpisodes(Collections.singletonList(new Episode(7, "Seven", "https://example.com/seven.mp4")));
        assertFalse(v.isLegacyMovie()); assertEquals(7, v.getEpisodes().get(0).getEpisodeNumber());
    }
    @Test public void latestUpdateWinsWithDeterministicUnknownDates() {
        Video old = new Video(); old.setTitle("Z"); old.setCreatedAt(new Date(100)); old.setUpdatedAt(new Date(300));
        Video fresh = new Video(); fresh.setTitle("A"); fresh.setCreatedAt(new Date(200));
        Video unknown = new Video(); unknown.setTitle("Unknown");
        List<Video> movies = new ArrayList<>(Arrays.asList(unknown, fresh, old));
        CatalogOrder.newestFirst(movies); assertEquals(Arrays.asList(old, fresh, unknown), movies);
    }
    @Test public void editorDraftRoundTripKeepsUncommittedEpisodeAndNewMovieIdentity() throws Exception {
        AdminDraft draft = new AdminDraft(); draft.movie = new Video(); draft.movie.setId("stable-new-id");
        draft.movie.setSchemaVersion(2); draft.movie.setTitle("Draft"); draft.movie.setTitleColor("#60A5FA");
        draft.episode = new Episode(4, "Unsaved", "https://example.com/4.mp4"); draft.originalNumber = 2;
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(data)) { out.writeObject(draft); }
        AdminDraft restored;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(data.toByteArray()))) { restored = (AdminDraft) in.readObject(); }
        assertFalse(restored.editing); assertEquals("stable-new-id", restored.movie.getId());
        assertEquals("#60A5FA", restored.movie.getTitleColor()); assertEquals(Integer.valueOf(2), restored.originalNumber);
        assertEquals(4, restored.episode.getEpisodeNumber());
    }
}
