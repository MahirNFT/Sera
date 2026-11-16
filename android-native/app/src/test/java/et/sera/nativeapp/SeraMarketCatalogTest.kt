package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraMarketCatalogTest {
    private val item=SeraMarketItem("1","Electrician service","Home wiring","service","Addis Ababa",500)
    @Test fun categoryAndTextMustBothMatch(){
        assertTrue(marketMatches(item,"electrician","service"))
        assertTrue(marketMatches(item,"ADDIS","all"))
        assertFalse(marketMatches(item,"electrician","product"))
        assertFalse(marketMatches(item,"driver","service"))
    }
    @Test fun emptyQueryDoesNotHideCategory(){
        assertTrue(marketMatches(item,"","service"))
        assertFalse(marketMatches(item,"","digital"))
    }
    @Test fun sellerDraftRejectsInvalidInputs(){
        assertTrue(validMarketDraft("Desk","Office desk","product","Addis",0))
        assertFalse(validMarketDraft("Desk","Office desk","product","Addis",-1))
        assertFalse(validMarketDraft("Desk","Office desk","other","Addis",50))
        assertFalse(validMarketDraft("x","Office desk","product","Addis",50))
        assertFalse(validMarketDraft("Desk","Office desk","product","Addis",null))
    }
}
