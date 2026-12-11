package ruby.ruby_races.net;

import java.util.Set;

/** What an optional companion client mod reported in its hello. Same shape as the plugin's CompanionInfo. */
public record CompanionInfo(String modId, String version, Set<String> features) {
    public boolean hasFeature(String f) { return features != null && features.contains(f); }
}
