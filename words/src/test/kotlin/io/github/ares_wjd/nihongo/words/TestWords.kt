package io.github.ares_wjd.nihongo.words

/** 시험용 단어. 순서 번호는 고유 번호와 같고, 숨긴 단어에는 없다. */
fun word(id: Int, topic: String = "동사", importance: Int = 3, hidden: Boolean = false) = Word(
    id = id, order = if (hidden) null else id, word = "語$id", kana = "ご", meanings = listOf("뜻$id"), pos = PartOfSpeech.NOUN, topic = topic,
    importance = importance, hidden = hidden, example = Example(
        "語${id}です。", "뜻입니다.", 0, 1 + "$id".length, ExampleSource.Own,
        listOf(listOf(ExamplePart(0, 1 + "$id".length, "ご", "뜻"), ExamplePart(1 + "$id".length, 2, ko = "~이에요"))),
    ),
)
