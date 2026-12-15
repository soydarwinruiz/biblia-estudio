package com.biblia.estudio

import com.biblia.estudio.domain.SearchQuery
import org.junit.Assert.*
import org.junit.Test

class SearchQueryTest {
    @Test fun punctuationAndOperators() {
        assertEquals("gracia* fe*", SearchQuery.build("gracia, fe"))
        assertEquals("gracia* OR fe*", SearchQuery.build("gracia OR fe", boolean = true))
        assertEquals("gracia* NOT fe*", SearchQuery.build("gracia NOT fe", boolean = true))
        assertEquals("gracia*", SearchQuery.build("gracia AND", boolean = true))
        assertEquals("\"gracia fe\"", SearchQuery.build("gracia, fe", exact = true))
        assertEquals("", SearchQuery.build("() --- \""))
    }
}
