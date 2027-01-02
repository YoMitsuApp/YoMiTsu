package io.github.yomitsuapp.yomitsu.core.network

import okhttp3.Interceptor
import okhttp3.Response
import okio.IOException
import io.github.yomitsuapp.yomitsu.core.exceptions.CloudFlareBlockedException
import io.github.yomitsuapp.yomitsu.core.exceptions.CloudFlareProtectedException
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.parsers.network.CloudFlareHelper

class CloudFlareInterceptor : Interceptor {

	override fun intercept(chain: Interceptor.Chain): Response {
		val request = chain.request()
		val source = request.tag(MangaSource::class.java)
		val response = chain.proceed(request)
		return when (CloudFlareHelper.checkResponseForProtection(response)) {
			CloudFlareHelper.PROTECTION_BLOCKED -> response.closeThrowing(
				CloudFlareBlockedException(
					url = request.url.toString(),
					source = source,
				),
			)

			CloudFlareHelper.PROTECTION_CAPTCHA -> response.closeThrowing(
				CloudFlareProtectedException(
					url = request.url.toString(),
					source = source,
					headers = request.headers,
				),
			)

			else -> {
				if (source != null) {
					val hasClearanceCookie =
						response.headers("Set-Cookie").any { it.contains("cf_clearance=", ignoreCase = true) } ||
							(response.isSuccessful && request.header("Cookie")?.contains("cf_clearance=", ignoreCase = true) == true)
					if (hasClearanceCookie) {
						onClearanceVerifiedListener?.invoke(source)
					}
				}
				response
			}
		}
	}

	private fun Response.closeThrowing(error: IOException): Nothing {
		try {
			close()
		} catch (e: Exception) {
			error.addSuppressed(e)
		}
		throw error
	}

	companion object {
		/**
		 * Hook registered by [io.github.yomitsuapp.yomitsu.core.BaseApp] to auto-dismiss any active
		 * per-source captcha notification the moment clearance cookies succeed.
		 */
		@Volatile
		var onClearanceVerifiedListener: ((MangaSource) -> Unit)? = null
	}
}
