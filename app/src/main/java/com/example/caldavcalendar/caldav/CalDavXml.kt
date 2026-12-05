package com.example.caldavcalendar.caldav

/** Генерация XML-тел запросов CalDAV. */
object CalDavXml {

    private const val HEADER = "<?xml version=\"1.0\" encoding=\"utf-8\" ?>"

    fun propfind(properties: List<String> = emptyList()): String {
        val props = if (properties.isEmpty()) {
            "<D:allprop/>"
        } else {
            properties.joinToString("\n") { "<D:$it/>" }
        }
        return """
            $HEADER
            <D:propfind xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
              <D:prop>
                $props
              </D:prop>
            </D:propfind>
        """.trimIndent()
    }

    fun mkcalendar(displayName: String): String {
        return """
            $HEADER
            <C:mkcalendar xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
              <D:set>
                <D:prop>
                  <D:displayname>$displayName</D:displayname>
                  <C:supported-calendar-component-set>
                    <C:comp name="VEVENT"/>
                    <C:comp name="VTODO"/>
                  </C:supported-calendar-component-set>
                </D:prop>
              </D:set>
            </C:mkcalendar>
        """.trimIndent()
    }

    fun calendarQuery(startUtc: String, endUtc: String): String {
        return """
            $HEADER
            <C:calendar-query xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
              <D:prop>
                <D:getetag/>
                <C:calendar-data/>
              </D:prop>
              <C:filter>
                <C:comp-filter name="VCALENDAR">
                  <C:comp-filter name="VEVENT">
                    <C:time-range start="$startUtc" end="$endUtc"/>
                  </C:comp-filter>
                </C:comp-filter>
              </C:filter>
            </C:calendar-query>
        """.trimIndent()
    }

    fun syncCollection(syncToken: String): String {
        return """
            $HEADER
            <D:sync-collection xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
              <D:sync-token>$syncToken</D:sync-token>
              <D:sync-level>1</D:sync-level>
              <D:prop>
                <D:getetag/>
                <C:calendar-data/>
              </D:prop>
            </D:sync-collection>
        """.trimIndent()
    }

    fun calendarMultiget(hrefs: List<String>): String {
        val items = hrefs.joinToString("\n") { "<D:href>$it</D:href>" }
        return """
            $HEADER
            <C:calendar-multiget xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
              <D:prop>
                <D:getetag/>
                <C:calendar-data/>
              </D:prop>
              $items
            </C:calendar-multiget>
        """.trimIndent()
    }
}