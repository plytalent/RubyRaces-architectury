package ruby.ruby_races.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import ruby.ruby_races.RubyRaces;

public record CelestialSyncPayload(boolean isCelestial, long dodgeStartTick) implements CustomPacketPayload
{
    public static final Type<CelestialSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RubyRaces.MOD_ID, "celestial_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CelestialSyncPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, CelestialSyncPayload::isCelestial, ByteBufCodecs.VAR_LONG, CelestialSyncPayload::dodgeStartTick, CelestialSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}