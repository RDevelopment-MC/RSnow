package net.rdevelopment.rsnow.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.protocol.nbt.NBTCompound;
import com.github.retrooper.packetevents.protocol.nbt.NBTFloat;
import com.github.retrooper.packetevents.protocol.nbt.NBTInt;
import com.github.retrooper.packetevents.protocol.nbt.NBTNumber;
import com.github.retrooper.packetevents.protocol.nbt.NBTString;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientSelectKnownPacks;
import com.github.retrooper.packetevents.wrapper.configuration.server.WrapperConfigServerRegistryData;
import net.rdevelopment.rsnow.RSnow;
import net.rdevelopment.rsnow.config.Settings;
import net.rdevelopment.rsnow.weather.ClientSky;

import java.util.List;
import java.util.UUID;

public final class BiomePackets implements PacketListener {

    public RSnow plugin;
    public PacketListenerCommon handle;
    public String[] colorKeys = {"grass_color", "foliage_color", "dry_foliage_color"};

    public BiomePackets(RSnow plugin) {
        this.plugin = plugin;
        handle = PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.NORMAL);
    }

    public boolean enabled() {
        Settings settings = plugin.getSettings();
        return !settings.clientBiomes || !settings.clientWeather || !settings.everywhere;
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Configuration.Client.SELECT_KNOWN_PACKS || enabled()) return;
        WrapperConfigClientSelectKnownPacks packet = new WrapperConfigClientSelectKnownPacks(event);
        if (packet.getKnownPacks().isEmpty()) return;
        packet.setKnownPacks(List.of());
        event.markForReEncode(true);
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Configuration.Server.REGISTRY_DATA || enabled()) return;
        WrapperConfigServerRegistryData packet = new WrapperConfigServerRegistryData(event);
        if (packet.getRegistryKey() == null || !packet.getRegistryKey().getKey().equals("worldgen/biome") || packet.getElements() == null) return;
        Settings settings = plugin.getSettings();
        ClientSky sky = plugin.getClientSky();
        int changed = 0;
        for (WrapperConfigServerRegistryData.RegistryElement element : packet.getElements()) {
            String id = element.getId().toString();
            if (!(element.getData() instanceof NBTCompound biome) || settings.excludedBiomes.contains(id)) continue;
            NBTNumber temperature = biome.getNumberTagOrNull("temperature");
            NBTCompound effects = biome.getCompoundTagOrNull("effects");
            if (temperature == null || temperature.getAsFloat() < 0.15f || !biome.getBooleanOr("has_precipitation", true) || effects == null) continue;
            int[] colors = sky.colors.get(id);
            if (colors == null) {
                boolean known = true;
                for (String key : colorKeys) known &= effects.contains(key);
                if (!known) continue;
            } else {
                boolean text = effects.getTagOrNull("water_color") instanceof NBTString;
                for (int i = 0; i < colorKeys.length; i++) {
                    if (!effects.contains(colorKeys[i])) effects.setTag(colorKeys[i], text ? new NBTString(String.format("#%06x", colors[i])) : new NBTInt(colors[i]));
                }
            }
            biome.setTag("temperature", new NBTFloat(0));
            sky.biomes.add(id);
            changed++;
        }
        if (changed == 0) return;
        event.markForReEncode(true);
        UUID id = event.getUser().getUUID();
        sky.players.add(id);
    }

    @Override
    public void onUserDisconnect(UserDisconnectEvent event) {
        UUID id = event.getUser().getUUID();
        plugin.getClientSky().players.remove(id);
    }
}
