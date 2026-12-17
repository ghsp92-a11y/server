package com.tokyvideo.proxy

import java.util.concurrent.ConcurrentHashMap

object PickStore {
    data class PickJob(var status: String = "waiting", var url: String? = null, var query: String = "")
    val jobs = ConcurrentHashMap<String, PickJob>()
    @Volatile var pendingPickId: String? = null
    @Volatile var pendingQuery: String? = null
    @Volatile var lastPickedUrl: String? = null

    fun createJob(id: String, q: String) {
        jobs[id] = PickJob("waiting", null, q)
        pendingPickId = id
        pendingQuery = q
    }
    fun complete(id: String, url: String) {
        jobs[id]?.apply { status = "picked"; this.url = url }
        lastPickedUrl = url
        if (pendingPickId == id) pendingPickId = null
    }
    fun get(id: String): PickJob? = jobs[id]
}
