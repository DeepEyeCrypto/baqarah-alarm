package com.scs.baqarahalarm

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URL
import java.net.URLStreamHandler
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Host JVM regression test; exercises the production checker over real loopback HTTP. */
fun main() {
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    var status = 503
    var body = ""
    server.createContext("/") { exchange ->
        val data = body.toByteArray()
        exchange.sendResponseHeaders(status, data.size.toLong())
        exchange.responseBody.use { it.write(data) }
    }
    server.start()
    try {
        URL.setURLStreamHandlerFactory { protocol ->
            if (protocol != "https") null else object : URLStreamHandler() {
                override fun openConnection(url: URL) = URL("http://127.0.0.1:${server.address.port}/").openConnection()
            }
        }
        fun fetch(): List<String> {
            val events = java.util.Collections.synchronizedList(mutableListOf<String>())
            val latch = CountDownLatch(1)
            val worker = AtomicReference<Thread>()
            fun record(event: String) { events.add(event); worker.set(Thread.currentThread()); latch.countDown() }
            UpdateChecker.fetch("2.23", { record(it?.version ?: "current") }, { record("error") })
            check(latch.await(5, TimeUnit.SECONDS)) { "Missing result" }
            worker.get().join(5000)
            return events.toList()
        }
        fun expect(label: String, expected: String) {
            val actual = fetch(); check(actual == listOf(expected)) { "$label: expected only $expected, got $actual" }
            println("PASS $label")
        }
        expect("unavailable endpoint never reports up-to-date", "error")
        status = 200
        body = """{"tag_name":"v2.23","assets":[]}"""
        expect("installed version", "current")
        body = """{"tag_name":"v2.24","assets":[]}"""
        expect("missing APK", "error")
        body = """{"tag_name":"v2.24","assets":[{"name":"BaqarahAlarm-v2.24.apk","size":3,"digest":"sha256:${"a".repeat(64)}","browser_download_url":"https://github.com/DeepEyeCrypto/baqarah-alarm/releases/download/v2.24/BaqarahAlarm-v2.24.apk"}]}"""
        expect("available APK", "2.24")
    } finally { server.stop(0) }
}
