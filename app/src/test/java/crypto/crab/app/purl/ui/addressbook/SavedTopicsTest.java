package crypto.crab.app.purl.ui.addressbook;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public final class SavedTopicsTest {
    private final SavedTopics topics = new SavedTopics();
    private final Set<String> selected = new HashSet<>();

    @Test public void renameDoesNotHideSelectionOrSelectReplacement() {
        selected.add("Alpha");
        topics.refresh(List.of("Beta","Gamma"), selected);
        assertEquals(Arrays.asList(null,"Beta","Gamma","Alpha"), topics.choices(selected));
        assertEquals(Set.of("Alpha"), topics.query(selected));
        topics.choose(selected,"Alpha",false);
        assertTrue(selected.isEmpty());
        assertEquals(Arrays.asList(null,"Beta","Gamma"),topics.choices(selected));
        topics.choose(selected,null,true);
        assertEquals(new HashSet<>(Arrays.asList(null,"Beta","Gamma")),selected);
    }

    @Test public void resettingAllDropsOnlyObsoleteTopicsAndNoneRemainsExplicit() {
        selected.add(null);
        topics.refresh(List.of("Alpha","Beta"),selected);
        topics.refresh(List.of("Beta","Gamma"),selected);
        assertFalse(selected.contains("Alpha"));
        topics.choose(selected,null,false);
        topics.refresh(List.of(),selected);
        assertTrue(selected.isEmpty());
        assertEquals(Arrays.asList((String)null),topics.choices(selected));
        topics.choose(selected,null,true);
        assertTrue(topics.choices(selected).isEmpty());
    }

    @Test public void noTopicIncludesAllBlankVariantsAndCanBeRemovedAfterLastDeletion() {
        selected.add("");
        topics.refresh(Arrays.asList(null,"","  ","A"),selected);
        assertEquals(Arrays.asList(null,"","A"),topics.choices(selected));
        assertEquals(new HashSet<>(Arrays.asList(null,"","  ")),topics.query(selected));
        topics.refresh(List.of(),selected);
        assertEquals(Arrays.asList(null,""),topics.choices(selected));
        topics.choose(selected,"",false);
        assertTrue(selected.isEmpty());
    }

    @Test public void choosingEveryLiveTopicDoesNotSilentlyDropAMissingOne() {
        selected.add("Old");
        topics.refresh(List.of("A"),selected);
        topics.choose(selected,"A",true);
        assertEquals(Set.of("A","Old"),selected);
        topics.choose(selected,null,true);
        assertFalse(selected.contains("Old"));
    }
}
