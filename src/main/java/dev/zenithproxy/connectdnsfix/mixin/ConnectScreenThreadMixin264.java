package dev.zenithproxy.connectdnsfix.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.Optional;

/**
 * 26.4+ variant of {@link ConnectScreenThreadMixin}. Since 26.4 the client runs on official
 * mappings ({@code net.minecraft.client.gui.screens.ConnectScreen$1}); the connector resolves its
 * address via {@code ServerNameResolver.resolveAddress(...)} and unwraps it with
 * {@code Optional.get()} before building the login handshake.
 *
 * <p>That unwrapped {@link InetSocketAddress} has no cached host name, so the later
 * {@code getHostName()} call falls back to a reverse (PTR) DNS lookup. Pinning the address with
 * {@link InetAddress#getByAddress(String, byte[])} stores the literal host name instead, so the
 * connector never leaves the thread blocked in DNS while a proxy's login timeout is ticking.
 *
 * <p>Wraps {@code Optional.get()} with {@code @WrapOperation} (not {@code @Redirect}) so
 * ViaFabricPlus' own wrapper on the same invocation chains with this one instead of competing.
 */
@Mixin(targets = "net.minecraft.client.gui.screens.ConnectScreen$1", remap = false)
public class ConnectScreenThreadMixin264 {
    private static String cachedHostName(InetSocketAddress address) {
        InetAddress inetAddress = address.getAddress();
        if (inetAddress == null) {
            return address.getHostString();
        }
        String text = inetAddress.toString();
        int separator = text.indexOf('/');
        return separator > 0 ? text.substring(0, separator) : inetAddress.getHostAddress();
    }

    private static InetSocketAddress withoutReverseLookup(InetSocketAddress address) {
        InetAddress inetAddress = address.getAddress();
        String host = cachedHostName(address);
        if (inetAddress == null || host.isEmpty() || inetAddress.getAddress() == null) {
            return address;
        }
        try {
            InetAddress pinned = InetAddress.getByAddress(host, inetAddress.getAddress());
            return new InetSocketAddress(pinned, address.getPort());
        } catch (UnknownHostException failure) {
            return address;
        }
    }

    @WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Ljava/util/Optional;get()Ljava/lang/Object;"))
    private Object cacheResolvedHostName(Optional<?> resolvedAddress, Operation<Object> original) {
        Object value = original.call(resolvedAddress);
        if (value instanceof InetSocketAddress address) {
            return withoutReverseLookup(address);
        }
        return value;
    }
}