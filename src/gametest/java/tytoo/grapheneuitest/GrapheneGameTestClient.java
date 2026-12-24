package tytoo.grapheneuitest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.config.GrapheneConfig;
import tytoo.grapheneui.api.config.GrapheneContainerConfig;
import tytoo.grapheneui.api.config.GrapheneHttpConfig;
import tytoo.grapheneui.api.hud.HudFrame;

import java.util.Set;
import java.util.function.Consumer;

public final class GrapheneGameTestClient implements ClientModInitializer {
    static final String OWNED_SITE = "https://graphene-bundled.invalid";
    static final String BUNDLED_PAGE_PREFIX = OWNED_SITE + "/page/";
    static final String PROXY_PREFIX = OWNED_SITE + "/cdn/";
    static final UpstreamAssetServer UPSTREAM = UpstreamAssetServer.start();

    /** Drawn on the real HUD while set. */
    static volatile Consumer<HudFrame> liveHud;

    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STOPPING.register(ignoredClient -> UPSTREAM.stop());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("graphene_gametest", "hud"), graphics -> {
            Consumer<HudFrame> hud = liveHud;
            if (hud != null && HudFrame.visible(Minecraft.getInstance())) hud.accept(HudFrame.of(graphics));
        });
        GrapheneCore.register(
                GrapheneGameTestClient.class,
                GrapheneConfig.builder()
                        .container(GrapheneContainerConfig.builder()
                                .http(GrapheneHttpConfig.builder().bindHost("127.0.0.1").randomPortInRange(22_000, 23_000).build())
                                .bundledPages(BUNDLED_PAGE_PREFIX, "assets/graphene_gametest/web/bundled/")
                                .proxiedAssets(PROXY_PREFIX, UPSTREAM.baseUrl(), Set.of("json", "png", "ttf"))
                                .build())
                        .build()
        );
    }
}
