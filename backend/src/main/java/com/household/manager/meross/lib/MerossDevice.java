package com.household.manager.meross.lib;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Lists;
import lombok.Synchronized;
import lombok.extern.slf4j.Slf4j;

import java.io.Serializable;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.household.manager.meross.lib.Abilities.TOGGLE;
import static com.household.manager.meross.lib.Abilities.TOGGLEX;

@Slf4j
public class MerossDevice {
    private static ObjectMapper mapper = JsonMapper.builderWithJackson2Defaults().build();
    private static final int CHANNEL_0 = 0;
    private final AttachedDevice device;
    private final MqttConnection connection;
    protected final String clientRequestTopic;
    //MQTT device
    private NetworkDevice mqttDevice;
    //Cached list of abilities
    private List<String> abilities;

    private List<Map> channels;
    private boolean[] state;

    public void initialize() throws MQTTException {
        this.abilities = getAbilities();
        this.mqttDevice = getSysData();
        this.channels = mqttDevice.getAll().getDigest().getTogglex();
        initStatesFromTogglexList(channels);
    }



    public void disconnect() {
        connection.disconnect();
    }

    public MerossDevice(AttachedDevice device, MqttConnection connection) {
        this.device = device;
        this.connection = connection;
        this.clientRequestTopic = "/appliance/" + device.getUuid() + "/subscribe";
        state = new boolean[device.getChannels().size()];
    }

    public Map toggle(boolean enabled) throws MQTTException {
        ImmutableMap<String, Serializable> payload = ImmutableMap.of(
                "channel", 0,
                "toggle", ImmutableMap.of("onoff", enabled? 1 : 0)
        );
        return connection.executecmd("SET", TOGGLE.getNamespace(), payload, clientRequestTopic);
    }

    public Map togglex(int channel, boolean enabled) throws MQTTException {
        Map<String, Serializable> payload = ImmutableMap.of(
                "togglex", ImmutableMap.of(
                        "onoff", enabled? 1:0,
                        "channel", channel,
                        "lmTime", System.currentTimeMillis()/1000)
        );
        return connection.executecmd("SET", TOGGLEX.getNamespace(), payload, clientRequestTopic);
    }

    private Map toggleChannel(int channel, boolean status) throws MQTTException, CommandTimeoutException, InterruptedException {
        if (this.getAbilities().contains(TOGGLE.getNamespace())) {
            return this.toggle(status);
        } else if (this.getAbilities().contains(TOGGLEX.getNamespace())) {
            return this.togglex(channel, status);

        } else {
            throw new MQTTException("The current device does not support neither TOGGLE nor TOGGLEX.");
        }
    }

    private int getChannelId(String channel) throws MQTTException {
        //Otherwise, if the passed channel looks like the channel spec, lookup its array indexindex
        //if a channel name is given, lookup the channel id from the name
        int i = 0;
        for (Map map : channels) {
            if (map.get("devName").equals(channel)) {
                return i;
            }
            i++;
        }
        throw new MQTTException("Invalid channel specified.");
    }


    private NetworkDevice getSysData() throws MQTTException {
        connection.executecmd("GET", "Appliance.System.All", ImmutableMap.of(), clientRequestTopic);
        try {
            final Map map = connection.receiveMessage();
            return mapper.convertValue(map, NetworkDevice.class);
        } catch (Exception e) {
            throw new MQTTException("error retrieving state: " + e.getMessage());
        }
    }

    List<Map> getChannels() {
        return this.channels;
    }

    @Synchronized
    private List<String> getAbilities() throws MQTTException {
        if (abilities == null) {
            try {
                connection.executecmd("GET", "Appliance.System.Ability", ImmutableMap.of(), clientRequestTopic);
                final Map map = connection.receiveMessage();
                return Lists.newArrayList(((Map<String, ?>)map.get("ability")).keySet());
            } catch (Exception e) {
                throw new MQTTException("error fetching device abilities: " + e.getMessage());
            }
        }
        return abilities;
    }

    public void consumeMessage(Map payload) throws MQTTException {
        this.handleNamespacePayload(payload);
    }

    Map getReport() throws MQTTException {
        return connection.executecmd("GET", "Appliance.System.Report", ImmutableMap.of(), clientRequestTopic);
    }

    boolean getChannelStatus(String channel) throws MQTTException {
        int c = this.getChannelId(channel);
        return this.state[c];
    }

    public Map turnOnChannel(int channel) throws MQTTException, CommandTimeoutException, InterruptedException {
        return this.toggleChannel(channel, true);
    }

    public Map turnOffChannel(int channel) throws MQTTException, CommandTimeoutException, InterruptedException {
        return this.toggleChannel(channel, false);
    }

    Map turnOn(String channel) throws InterruptedException, CommandTimeoutException, MQTTException {
        int c = this.getChannelId(channel);
        return this.toggleChannel(c, true);
    }

    Map turnOff(String channel) throws InterruptedException, CommandTimeoutException, MQTTException {
        int c = this.getChannelId(channel);
        return this.toggleChannel(c, false);
    }

    boolean supportsConsumptionReading() throws MQTTException {
        return getAbilities().contains(Abilities.CONSUMPTIONX.getNamespace());
    }

    boolean supportsElectricityReading() throws MQTTException {
        return getAbilities().contains(Abilities.ELECTRICITY.getNamespace());
    }

    Map getPowerConsumption() throws MQTTException {
        if (getAbilities().contains(Abilities.CONSUMPTIONX.getNamespace())) {
            return connection.executecmd("GET", Abilities.CONSUMPTIONX.getNamespace(), ImmutableMap.of(), clientRequestTopic);
        } else return null;
    }

    Map getElectricity() throws MQTTException {
        if (getAbilities().contains(Abilities.ELECTRICITY.getNamespace())) {
            return connection.executecmd("GET", Abilities.ELECTRICITY.getNamespace(), ImmutableMap.of(), clientRequestTopic);
        } else return null;
    }

    /**
     * Liest die aktuellen Elektrizitätswerte (Appliance.Control.Electricity) synchron:
     * Kommando senden, dann blockierend auf die Geräteantwort warten (gleiches Muster
     * wie getSysData/getAbilities — executecmd selbst liefert immer null).
     *
     * @return Antwort-Payload, z. B. { "electricity": { "channel", "current" (mA),
     *         "voltage" (0,1 V), "power" (mW) } }, oder null wenn das Gerät die
     *         Fähigkeit nicht unterstützt
     */
    public Map readElectricity() throws MQTTException {
        if (!getAbilities().contains(Abilities.ELECTRICITY.getNamespace())) {
            return null;
        }
        connection.executecmd("GET", Abilities.ELECTRICITY.getNamespace(), ImmutableMap.of(), clientRequestTopic);
        try {
            return connection.receiveMessage();
        } catch (Exception e) {
            throw new MQTTException("error retrieving electricity: " + e.getMessage());
        }
    }

    protected void handleNamespacePayload(Map payload) throws MQTTException {
        if (getAbilities().contains(TOGGLE.getNamespace())) {
            final Map<String, ?> toggle = (Map<String, ?>) payload.get("toggle");
            this.state[MerossDevice.CHANNEL_0] = Boolean.parseBoolean(toggle.get("onoff").toString());
        } else if (getAbilities().contains(TOGGLEX.getNamespace())) {
            if (payload.get("togglex") instanceof List) {
                initStatesFromTogglexList((List) payload.get("togglex"));
            } else if (payload.get("togglex") instanceof Map) {
                initStatesFromTogglexMap((Map) payload.get("togglex"));
            }
        } else if ("".equals(Abilities.ONLINE.getNamespace())) {
            log.info("Online keep alive received: " + payload);
        } else {
            log.error("Unknown/Unsupported namespace: {} for device {}", "", device.getDevName());
        }
    }

    private void initStatesFromTogglexMap(Map map) {
        int channelindex = Integer.parseInt(map.get("channel").toString());
        // The cloud device list carries no channel metadata, so the initial array may be too small.
        if (channelindex >= state.length) {
            state = Arrays.copyOf(state, channelindex + 1);
        }
        this.state[channelindex] = map.get("onoff").toString().equals("1");
    }

    private void initStatesFromTogglexList(List list) {
        for (Map map : (List<Map>) list) {
            initStatesFromTogglexMap(map);
        }
        log.info("Initialized state: " + Arrays.toString(state));
    }
    //
//    Map getWifilist() throws InterruptedException, CommandTimeoutException, MQTTException {
//        return executecmd("GET", "Appliance.Config.WifiList", ImmutableMap.of(), LONG_TIMEOUT, clientresponsetopic, clientRequestTopic);
//    }
//
//    Map getTrace() throws InterruptedException, CommandTimeoutException, MQTTException {
//        return executecmd("GET", "Appliance.Config.Trace", ImmutableMap.of(), SHORT_TIMEOUT, clientresponsetopic, clientRequestTopic);
//    }
//
//    Map getDebug() throws InterruptedException, CommandTimeoutException {
//        return executecmd("GET", "Appliance.System.Debug", ImmutableMap.of(), SHORT_TIMEOUT, clientresponsetopic, clientRequestTopic);
//    }

}