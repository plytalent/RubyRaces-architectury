package ruby.ruby_races.fabric;

import net.fabricmc.api.ModInitializer;
import ruby.ruby_races.RubyRaces;

public final class RubyRacesFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        RubyRaces.init();
    }
}
