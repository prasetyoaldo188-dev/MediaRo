package id.my.mediaro.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.my.mediaro.R
import id.my.mediaro.domain.model.NetworkState
import id.my.mediaro.domain.model.NetworkStatus
import id.my.mediaro.domain.model.NetworkTransport
import id.my.mediaro.ui.theme.LocalMediaRoExtendedColors
import id.my.mediaro.ui.theme.MediaRoSpacing

@Composable
fun MediaRoConnectivityStatus(
    status: NetworkStatus,
    modifier: Modifier = Modifier,
    onBrand: Boolean = false,
    showDetail: Boolean = true,
) {
    val appearance = statusAppearance(status.state, onBrand)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(appearance.indicatorColor, CircleShape),
        )
        Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
        Text(
            text = stringResource(appearance.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = appearance.contentColor,
        )
        if (showDetail) {
            val detail = connectivityDetail(status)
            if (detail != null) {
                Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
                Text(
                    text = "· $detail",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (onBrand) {
                        Color.White.copy(alpha = 0.86f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun connectivityDetail(status: NetworkStatus): String? {
    val parts = mutableListOf<String>()
    for (transport in status.transports.sortedBy { it.ordinal }) {
        parts += stringResource(transportLabelRes(transport))
    }
    when (status.isMetered) {
        true -> parts += stringResource(R.string.network_metered)
        false -> parts += stringResource(R.string.network_unmetered)
        null -> Unit
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@StringRes
private fun transportLabelRes(transport: NetworkTransport): Int = when (transport) {
    NetworkTransport.WIFI -> R.string.network_transport_wifi
    NetworkTransport.CELLULAR -> R.string.network_transport_cellular
    NetworkTransport.ETHERNET -> R.string.network_transport_ethernet
    NetworkTransport.VPN -> R.string.network_transport_vpn
    NetworkTransport.BLUETOOTH -> R.string.network_transport_bluetooth
    NetworkTransport.OTHER -> R.string.network_transport_other
    NetworkTransport.UNKNOWN -> R.string.network_transport_unknown
}

@Composable
private fun statusAppearance(
    state: NetworkState,
    onBrand: Boolean,
): ConnectivityAppearance {
    if (onBrand) {
        val ext = LocalMediaRoExtendedColors.current
        return ConnectivityAppearance(
            labelRes = when (state) {
                NetworkState.UNKNOWN -> R.string.network_status_unknown
                NetworkState.OFFLINE -> R.string.network_status_offline
                NetworkState.LOCAL_ONLY -> R.string.network_status_local_only
                NetworkState.INTERNET_UNVERIFIED -> R.string.network_status_unverified
                NetworkState.CAPTIVE_PORTAL -> R.string.network_status_captive_portal
                NetworkState.ONLINE -> R.string.network_status_online
            },
            contentColor = Color.White,
            indicatorColor = when (state) {
                NetworkState.ONLINE -> ext.heroGlow
                NetworkState.OFFLINE -> ext.heroHighlight
                else -> Color.White
            },
        )
    }

    return when (state) {
        NetworkState.UNKNOWN -> ConnectivityAppearance(
            labelRes = R.string.network_status_unknown,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            indicatorColor = MaterialTheme.colorScheme.outline,
        )

        NetworkState.OFFLINE -> ConnectivityAppearance(
            labelRes = R.string.network_status_offline,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            indicatorColor = MaterialTheme.colorScheme.error,
        )

        NetworkState.LOCAL_ONLY -> ConnectivityAppearance(
            labelRes = R.string.network_status_local_only,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            indicatorColor = MaterialTheme.colorScheme.secondary,
        )

        NetworkState.INTERNET_UNVERIFIED -> ConnectivityAppearance(
            labelRes = R.string.network_status_unverified,
            contentColor = LocalMediaRoExtendedColors.current.onWarningContainer,
            indicatorColor = LocalMediaRoExtendedColors.current.warning,
        )

        NetworkState.CAPTIVE_PORTAL -> ConnectivityAppearance(
            labelRes = R.string.network_status_captive_portal,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            indicatorColor = MaterialTheme.colorScheme.tertiary,
        )

        NetworkState.ONLINE -> ConnectivityAppearance(
            labelRes = R.string.network_status_online,
            contentColor = LocalMediaRoExtendedColors.current.onSuccessContainer,
            indicatorColor = LocalMediaRoExtendedColors.current.success,
        )
    }
}

private data class ConnectivityAppearance(
    @StringRes val labelRes: Int,
    val contentColor: Color,
    val indicatorColor: Color,
)
