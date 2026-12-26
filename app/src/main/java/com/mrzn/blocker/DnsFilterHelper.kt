/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.content.Context
import android.content.Intent
import android.provider.Settings

object DnsFilterHelper {
    const val CF_HOSTNAME = "family.cloudflare-dns.com"

    fun isEnabled(ctx: Context): Boolean {
        return try {
            val mode = Settings.Global.getString(ctx.contentResolver, "private_dns_mode") ?: ""
            val host = Settings.Global.getString(ctx.contentResolver, "private_dns_specifier") ?: ""
            mode == "hostname" && (host.contains("cloudflare-dns.com") || host.contains("cleanbrowsing.org"))
        } catch (_: Exception) { false }
    }

    fun openPrivateDnsSettings(ctx: Context): Boolean {
        return try {
            // ★ শুধু সাধারণ সেটিংস ওপেন করবে
            val i = Intent(Settings.ACTION_SETTINGS)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
            true
        } catch (_: Exception) { false }
    }
}
