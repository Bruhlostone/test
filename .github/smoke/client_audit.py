"""CI only: a made-up power, model and animation script, plus a test class that joins a world with them.

It checks that the mixins apply and the animation and arm-rendering code runs in a real game client.
Only run this on a throwaway checkout, because it writes into src/ and run/.
"""
import json
import struct
import zlib
from pathlib import Path

RES = Path('src/main/resources')


def write(path, data):
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(data, bytes):
        target.write_bytes(data)
    else:
        target.write_text(data if isinstance(data, str) else json.dumps(data, indent=2))


def png(size):
    rows = b''.join(b'\x00' + b'\x80\x20\x20\xff' * size for _ in range(size))
    chunk = lambda kind, body: struct.pack('>I', len(body)) + kind + body + struct.pack('>I', zlib.crc32(kind + body))
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(rows)) + chunk(b'IEND', b''))


for name, empty in (('attachment_defaults', {'alienevo:score_ciscore': 0}), ('codex', {}), ('items', []), ('particles', []),
                    ('sounds', []), ('tabs', []), ('score_mirror', {'CiScore': {'value': 'score_ciscore'}})):
    write(RES / f'alienevo_generated/{name}.json', empty)
write(RES / 'data/alienevo/tracked_scores.json', {'objectives': ['CiScore']})
write(RES / 'addon/alienevo/data_attachment/score_ciscore.json',
      {'type': 'palladium:integer', 'sync_with': 'all', 'copy_on_death': True, 'default': 0})

write(RES / 'data/alienevo/palladium/power/fixture_anim.json', {
    'name': {'text': 'Fixture'}, 'icon': 'alienevo:textures/gui/empty.png',
    'abilities': {'base': {'type': 'palladium:dummy', 'properties': {'animation_timer': 20}},
                  'arms': {'type': 'palladium:show_both_arms'}},
})
write(RES / 'assets/alienevo/palladium/power_renderers/fixture_anim.json', {'render_layers': {
    'alienevo:fixture_layer': {'type': 'palladium:ability_enabled', 'ability': 'alienevo:fixture_anim#base'}}})
write(RES / 'assets/alienevo/palladium/render_layers/fixture_layer.json', {
    'type': 'geckolib:render_layer', 'model': 'alienevo:fixture', 'texture': 'alienevo:textures/models/fixture.png',
    'bones': {'right_arm': 'armorRightArm', 'left_arm': 'armorLeftArm'}})
write(RES / 'assets/alienevo/geckolib/models/fixture.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{
    'description': {'identifier': 'geometry.fixture', 'texture_width': 16, 'texture_height': 16},
    'bones': [{'name': 'armorRightArm', 'pivot': [-5, 22, 0],
               'cubes': [{'origin': [-8.5, 14, -2.5], 'size': [5, 4, 5], 'uv': [0, 0]}]},
              {'name': 'armorLeftArm', 'pivot': [5, 22, 0],
               'cubes': [{'origin': [3.5, 14, -2.5], 'size': [5, 4, 5], 'uv': [0, 0]}]}]}]})
write(RES / 'assets/alienevo/textures/models/fixture.png', png(16))

write(RES / 'assets/alienevo/anim_scripts/index.json', ['ci/fixture.js'])
write(RES / 'assets/alienevo/anim_scripts/ci/fixture.js', """
PalladiumEvents.registerAnimations((event) => {
    event.registerForPower('ci/arm', 'alienevo:fixture_anim', 200, (builder) => {
        let t = animationUtil.getAnimationTimerAbilityValue(
            builder.getPlayer(), 'alienevo:fixture_anim', 'base', builder.getPartialTicks());
        if (t > 0) {
            builder.get('right_arm').setXRotDegrees(-90).rotateY(builder.getModel().head.yRot * 0).animate('easeOutBack', t);
            builder.get('left_arm').setZRotDegrees(-40).setX(5).moveZ(1).animate('InOutCubic', t);
            builder.get('body').setY(2).rotateYDegrees(10).scaleY(1.1).animate('linear', t);
        }
    });
});
ClientEvents.tick(event => {
    if (abilityUtil.hasPower(event.player, 'alienevo:fixture_anim')) {
        event.player.persistentData.seen = Client.options.getCameraType() + Client.options.bobView().get();
    }
});
""")

java = Path('src/main/java/net/habb/alienevo')
write(java / 'CiServer.java', """
package net.habb.alienevo;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** CI only: the dedicated server runs a script through the animation engine, creates a world and stops. */
@EventBusSubscriber(modid = "alienevo", value = Dist.DEDICATED_SERVER)
public final class CiServer {
    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        var log = com.mojang.logging.LogUtils.getLogger();
        var scripts = new net.habb.alienevo.client.anim.AnimationScripts(log::error);
        scripts.load("ci", "PalladiumEvents.registerAnimations(e => e.registerForPower('ci/a', 'alienevo:x', 1,"
                + " b => b.get('head').setXRot(1).animate('easeOutBack', 1)))");
        var host = new net.habb.alienevo.client.anim.AnimationScripts.Host() {
            public boolean isEnabled(String power, String ability) { return true; }
            public boolean hasPower(String power) { return true; }
            public float[] timer(String power, String ability, float partialTick) { return null; }
            public boolean crouching() { return false; }
            public String camera() { return "first_person"; }
            public void camera(String mode) { }
            public boolean viewBobbing() { return true; }
            public void viewBobbing(boolean on) { }
        };
        log.info("CI SCRIPTS ran {} changes", scripts.run(host, new float[7][9], false, 0, false).size());
        event.getServer().halt(false);
    }
}
""")
write(java / 'client/CiAudit.java', """
package net.habb.alienevo.client;

import com.mojang.logging.LogUtils;
import net.habb.alienevo.util.Pal;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/** CI only. */
@EventBusSubscriber(modid = "alienevo", value = Dist.CLIENT)
public final class CiAudit {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static int waiting;
    private static int ticks;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            if (++waiting % 200 == 0) {
                LOGGER.info("CI AUDIT waiting, screen {}", minecraft.screen);
            }
            if (waiting == 3000) {
                LOGGER.error("CI AUDIT FAILED never joined a world");
                minecraft.stop();
            }
            return;
        }
        ticks++;
        if (ticks == 40) {
            var server = minecraft.getSingleplayerServer();
            var id = minecraft.player.getUUID();
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                LOGGER.info("CI AUDIT power added {}", Pal.addPower(player, "alienevo:fixture_anim"));
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                        "scoreboard players set " + player.getScoreboardName() + " CiScore -1");
            });
        }
        if (ticks == 120) {
            LOGGER.info("CI AUDIT first person, ability {}",
                    Pal.isAbilityEnabled(minecraft.player, "alienevo:fixture_anim", "base"));
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (ticks == 200) {
            Object renderer = minecraft.getEntityRenderDispatcher().getRenderer(minecraft.player);
            PlayerModel model = (PlayerModel) ((LivingEntityRenderer<?, ?, ?>) renderer).getModel();
            boolean posed = Math.abs(model.rightArm.xRot + Math.PI / 2) < 0.05 && Math.abs(model.leftArm.z - 1) < 0.2;
            posed &= bothArmsKept();
            int mirrored = net.habb.alienevo.util.Data.propInt(minecraft.player, "score_ciscore");
            LOGGER.info("CI AUDIT score seen by the client {}", mirrored);
            posed &= mirrored == -1;
            LOGGER.info("CI AUDIT right arm xRot {} left arm z {}", model.rightArm.xRot, model.leftArm.z);
            if (posed) {
                LOGGER.info("CI AUDIT OK");
            } else {
                LOGGER.error("CI AUDIT FAILED the model was not posed");
            }
            minecraft.stop();
        }
    }

    /** Looks into the arm-pose mixin: after first-person rendering it must hold a pose for both arms. */
    private static boolean bothArmsKept() {
        try {
            Class<?> renderer = Class.forName("net.threetag.palladium.compat.geckolib.client.layer.GeoRenderLayerRenderer");
            for (var field : renderer.getDeclaredFields()) {
                if (field.getName().contains("alienevo$poses")) {
                    field.setAccessible(true);
                    var kept = ((java.util.Map<?, ?>) field.get(null)).values();
                    LOGGER.info("CI AUDIT first-person arm poses {}", kept.stream()
                            .map(value -> ((java.util.Map<?, ?>) value).keySet().toString()).toList());
                    return kept.stream().anyMatch(value -> ((java.util.Map<?, ?>) value).size() >= 2);
                }
            }
            LOGGER.error("CI AUDIT the arm mixin is missing");
        } catch (ReflectiveOperationException e) {
            LOGGER.error("CI AUDIT", e);
        }
        return false;
    }
}
""")

write('run/eula.txt', 'eula=true\n')
write('run/server.properties', 'level-type=minecraft\\:flat\nonline-mode=false\nspawn-protection=0\n')
write('run/options.txt', 'onboardAccessibility:false\nskipMultiplayerWarning:true\ntutorialStep:none\n'
                         'pauseOnLostFocus:false\nsoundCategory_master:0.0\nrenderDistance:3\nnarrator:0\n')
write('run/config/fml.toml', 'earlyWindowControl = false\n')
with open('build.gradle', 'a') as gradle:
    gradle.write("\nneoForge { runs { client { programArguments.addAll('--quickPlaySingleplayer', 'ci') } } }\n")
