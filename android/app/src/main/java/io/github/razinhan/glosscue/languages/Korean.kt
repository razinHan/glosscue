package io.github.razinhan.glosscue.languages

object Korean : Language("ko", "Korean", "ko-KR", tested = true) {
    // How Korean sentences end. After anything else, such as -고, -는데 or 저희가, more is coming.
    // The speech recognition puts a full stop after every small pause, so the full stop itself says nothing here.
    private val ENDING = Regex("""(?:[요죠다까네지자야래대냐니군걸음해돼줘봐어아]|거든|안녕|여러분|[화파]이팅)[.!~]*$|[?]$""")
    private val MORE = Regex("""(?:언니|니까|마다|보다|부터|이나|거나|하나|하다|어서|아서|^음|^어|^아| 어| 음| 아)[.!~]*$""")

    override fun ends(text: String) = ENDING.containsMatchIn(text) && !MORE.containsMatchIn(text)
}
