package dev.zenithproxy.connectdnsfix.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.net.InetSocketAddress;
import java.util.regex.Pattern;

/**
 * Avoids the reverse DNS (PTR) lookup that {@link InetSocketAddress#getHostName()} performs for
 * bare IPv4 / IPv6 server addresses on the pre-26.4 Minecraft runtime (intermediary mappings).
 *
 * <p>Minecraft 1.21.x builds the connector status message from {@code getHostName()} inside the
 * {@code ConnectScreen$1} connector thread. For an address given as a bare IP literal this
 * falls back to a PTR query, which can hang on filtered DNS setups.
 *
 * <p>Targets {@code net.minecraft.class_412$1} (intermediary name of {@code ConnectScreen$1});
 * 26.4+ uses official names and is handled by {@link ConnectScreenThreadMixin264}.
 */
@Mixin(targets = "net.minecraft.class_412$1", remap = false)
public class ConnectScreenThreadMixin {
    private static final Pattern IPV4_LITERAL = Pattern.compile("^(?:\\d{1,3}\\.){3}\\d{1,3}$");

    private static boolean isIpLiteral(String host) {
        // Bare IPv4 is dotted-quad; a bare IPv6 literal always contains a colon (brackets and
        // zone ids included). Host names cannot contain a colon.
        return IPV4_LITERAL.matcher(host).matches() || host.indexOf(':') >= 0;
    }

    @WrapOperation(
            method = "run",
            at = @At(value = "INVOKE", target = "Ljava/net/InetSocketAddress;getHostName()Ljava/lang/String;"))
    private String preserveNumericHostName(InetSocketAddress address, Operation<String> original) {
        String host = address.getHostString();
        if (isIpLiteral(host)) {
            return host;
        }
        return original.call(address);
    }
}