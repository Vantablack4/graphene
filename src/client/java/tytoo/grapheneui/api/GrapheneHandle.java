package tytoo.grapheneui.api;

import tytoo.grapheneui.api.config.GrapheneConfig;
import tytoo.grapheneui.api.config.GrapheneContainerConfig;
import tytoo.grapheneui.api.config.GrapheneGlobalConfig;
import tytoo.grapheneui.api.runtime.GrapheneRuntime;
import tytoo.grapheneui.api.url.GrapheneAssetUrls;

@SuppressWarnings("unused")
public interface GrapheneHandle {
    String id();

    GrapheneConfig config();

    GrapheneContainerConfig containerConfig();

    GrapheneGlobalConfig globalConfig();

    GrapheneGlobalConfig effectiveGlobalConfig();

    GrapheneRuntime runtime();

    GrapheneAssetUrls appAssets();

    GrapheneAssetUrls classpathAssets();

    GrapheneAssetUrls httpAssets();

    String httpUrl(String path);

    /**
     * Returns the URL of {@code path} on this mod's site {@code name}, configured with
     * {@code GrapheneContainerConfig.Builder.site(name, jarDirectory)}: {@code https://<modid>-<name>.graphene.invalid/<path>}
     * with the mod ID sanitised into one host label. Leading slashes on {@code path} are ignored; an empty path is the
     * site root.
     *
     * @throws IllegalArgumentException if this mod has no site with that name
     */
    String siteUrl(String name, String path);
}
