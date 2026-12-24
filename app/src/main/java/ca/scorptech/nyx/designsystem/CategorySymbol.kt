package ca.scorptech.nyx.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.Normalizer

// Prefer specific words over general ones, e.g. "Car insurance" and "Pet food".
// Keep vectors lazy so a single row doesn't build the whole icon collection.
internal enum class CategorySymbol(val icon: () -> ImageVector, val tint: Color?, val words: String) {
    Insurance({ Icons.Outlined.Shield }, Color(0xFFBFD6EB), "insurance premiums"),
    Tax({ Icons.AutoMirrored.Outlined.ReceiptLong }, Coral, "tax taxes taxation gst hst vat"),
    Savings({ Icons.Outlined.Savings }, Mint, "savings saving reserve emergency retirement pension"),
    Investments({ Icons.AutoMirrored.Outlined.TrendingUp }, Mint, "investment investments investing stocks shares dividends dividend etf tfsa rrsp"),
    Refund({ Icons.Outlined.Replay }, Mint, "refund refunds cashback rewards reimbursement reimbursements rebate rebates"),
    Gifts({ Icons.Outlined.CardGiftcard }, Color(0xFFFF9888), "gift gifts presents birthday birthdays"),
    Donations({ Icons.Outlined.FavoriteBorder }, Color(0xFF74D8E2), "donation donations charity giving tithe tithes zakat sadaqah"),
    Pets({ Icons.Outlined.Pets }, Color(0xFFFAB680), "pet pets dog dogs cat cats vet veterinary"),
    Childcare({ Icons.Outlined.ChildCare }, Color(0xFF9AA8FF), "childcare daycare babysitting nanny baby kids children child diapers"),
    Groceries({ Icons.Outlined.ShoppingCart }, Mint, "grocery groceries supermarket supermarkets produce pantry"),
    Coffee({ Icons.Outlined.LocalCafe }, Color(0xFFFFDFA3), "coffee cafes cafe tea espresso starbucks"),
    Dining({ Icons.Outlined.DinnerDining }, Color(0xFFFDAA80), "dining restaurants restaurant takeout takeaway breakfast lunch dinner brunch doordash"),
    Drinks({ Icons.Outlined.LocalBar }, Color(0xFFFFDFA3), "alcohol beer wine bar bars pub drinks nightlife"),
    Fuel({ Icons.Outlined.LocalGasStation }, Coral, "fuel gas gasoline petrol diesel"),
    Parking({ Icons.Outlined.LocalParking }, Ice, "parking toll tolls"),
    Taxi({ Icons.Outlined.LocalTaxi }, Color(0xFFFFDFA3), "taxi taxis uber lyft rideshare cab cabs"),
    Hotel({ Icons.Outlined.Hotel }, Ice, "hotel hotels lodging airbnb accommodation"),
    Repairs({ Icons.Outlined.Build }, Ice, "maintenance repairs repair tools hardware renovation renovations diy workshop"),
    Furniture({ Icons.Outlined.Chair }, Color(0xFFFFC788), "furniture furnishing furnishings decor appliances"),
    Garden({ Icons.Outlined.LocalFlorist }, Mint, "garden gardening lawn plants flowers"),
    Cleaning({ Icons.Outlined.CleaningServices }, Color(0xFF88E6EC), "cleaning laundry housekeeping"),
    Internet({ Icons.Outlined.Wifi }, Color(0xFFA3F6FF), "internet wifi broadband isp"),
    Phone({ Icons.Outlined.Smartphone }, Color(0xFF55C6FE), "phone phones cellphone mobile cellular telecom"),
    Electricity({ Icons.Outlined.Bolt }, Coral, "electricity electric hydro power energy"),
    Water({ Icons.Outlined.WaterDrop }, Color(0xFF66BBFF), "water sewer"),
    Heating({ Icons.Outlined.Whatshot }, Coral, "heat heating"),
    Books({ Icons.AutoMirrored.Outlined.MenuBook }, Color(0xFF859CFC), "book books bookstore reading textbooks"),
    Education({ Icons.Outlined.School }, Color(0xFFA4B6FF), "education school university college tuition learning classes courses training"),
    Fitness({ Icons.Outlined.FitnessCenter }, Mint, "fitness gym gyms yoga workout exercise"),
    Sports({ Icons.Outlined.SportsSoccer }, Mint, "sport sports soccer football basketball tennis hockey"),
    Pharmacy({ Icons.Outlined.Medication }, Color(0xFF74D8E2), "pharmacy prescriptions medicine medicines medications drugs"),
    Health({ Icons.Outlined.MonitorHeart }, Mint, "health healthcare hospital medical dentist dental doctor doctors therapy vision wellness"),
    PersonalCare({ Icons.Outlined.Spa }, Coral, "beauty cosmetics makeup skincare grooming salon spa hair haircut haircuts barber toiletries hygiene"),
    Clothes({ Icons.Outlined.Checkroom }, Color(0xFF88E6EC), "clothes clothing fashion apparel shoes footwear accessories"),
    Music({ Icons.Outlined.MusicNote }, Ice, "music spotify instruments"),
    Movies({ Icons.Outlined.Movie }, Color(0xFFF8D580), "movie movies cinema tv streaming netflix youtube cable"),
    Games({ Icons.Outlined.SportsEsports }, Color(0xFF9AA8FF), "games gaming videogames"),
    Concerts({ Icons.Outlined.ConfirmationNumber }, Color(0xFFF8D580), "concerts concert tickets events entertainment recreation fun theater theatre"),
    Hobbies({ Icons.Outlined.Palette }, Ice, "hobbies hobby art arts crafts photography"),
    Technology({ Icons.Outlined.Devices }, Color(0xFF55C6FE), "tech technology electronics devices gadgets computer software apps laptop"),
    Car({ Icons.Outlined.DirectionsCar }, Color(0xFF66BBFF), "car cars auto automotive vehicle vehicles driving"),
    Transport({ Icons.Outlined.Train }, Color(0xFF66BBFF), "transport transportation transit train bus metro subway rail commute commuting"),
    Travel({ Icons.Outlined.Flight }, Color(0xFF51F9DE), "travel trips trip vacation vacations holiday holidays flight flights airfare airlines"),
    Housing({ Icons.Outlined.Home }, Ice, "housing home house rent mortgage apartment condo household property"),
    Food({ Icons.Outlined.Restaurant }, Color(0xFFFFC788), "food meals snacks bakery eating"),
    Subscriptions({ Icons.Outlined.Subscriptions }, Ice, "subscriptions subscription membership memberships"),
    Work({ Icons.Outlined.BusinessCenter }, Ice, "business work office freelance freelancing"),
    Income({ Icons.Outlined.AccountBalanceWallet }, Mint, "income salary salaries paycheck payroll pay wages wage bonus bonuses earnings commission"),
    Debt({ Icons.Outlined.Payments }, Coral, "debt debts loan loans repayment repayments installment installments"),
    Transfers({ Icons.Outlined.CurrencyExchange }, Mint, "transfer transfers remittance remittances etransfer"),
    CreditCard({ Icons.Outlined.CreditCard }, Ice, "credit debit"),
    Bank({ Icons.Outlined.AccountBalance }, Color(0xFF9AA8FF), "fee fees charges interest bank banking finance"),
    Cash({ Icons.Outlined.LocalAtm }, Mint, "cash atm withdrawal withdrawals"),
    Bills({ Icons.AutoMirrored.Outlined.ReceiptLong }, Color(0xFFF8D580), "bill bills utilities utility"),
    Shopping({ Icons.Outlined.ShoppingBag }, Coral, "shopping purchases retail amazon"),
    Family({ Icons.Outlined.FamilyRestroom }, Ice, "family parents relatives"),
    Other({ Icons.Outlined.MoreHoriz }, null, "other misc miscellaneous"),
    Unassigned({ Icons.Outlined.Remove }, null, "unassigned"),
}

private val byWord = buildMap {
    for (symbol in CategorySymbol.entries) for (word in symbol.words.split(' ')) put(word, symbol)
}

private val byPhrase = mapOf(
    "personal care" to CategorySymbol.PersonalCare,
    "self care" to CategorySymbol.PersonalCare,
    "natural gas" to CategorySymbol.Heating,
    "gas bill" to CategorySymbol.Heating,
    "fast food" to CategorySymbol.Dining,
    "eating out" to CategorySymbol.Dining,
    "take out" to CategorySymbol.Dining,
    "uber eats" to CategorySymbol.Dining,
    "wi fi" to CategorySymbol.Internet,
    "cash back" to CategorySymbol.Refund,
    "ride share" to CategorySymbol.Taxi,
)

private val accents = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

// Only the category label participates. Never inspect descriptions or change category identity.
internal fun categorySymbol(name: String): CategorySymbol? {
    val label = name.trim().lowercase()
    byWord[label]?.let { return it }
    byPhrase[label]?.let { return it }
    val normalized = Normalizer.normalize(label, Normalizer.Form.NFD).replace(accents, "")
    val words = normalized.split(separators)
    var match: CategorySymbol? = null
    for ((index, word) in words.withIndex()) {
        if (index > 0) byPhrase["${words[index - 1]} $word"]?.let { return it }
        val symbol = byWord[word] ?: continue
        if (match == null || symbol < match) match = symbol
    }
    return match
}
