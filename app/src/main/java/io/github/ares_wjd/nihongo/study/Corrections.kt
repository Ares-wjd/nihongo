package io.github.ares_wjd.nihongo.study

import io.github.ares_wjd.nihongo.words.CorrectionKind

/**
 * 업데이트로 보여 주는 뜻이나 읽기가 정정된 단어를 다시 새 단어로 되돌린다. 앱을 열 때 한 번 부른다.
 * 되돌리면 단어 상태가 없어지고 처리한 정정 번호가 남으므로, 다시 불러도 같은 정정을 두 번 처리하지 않는다.
 * 답 기록과 메모는 지우지 않는다.
 */
fun applyCorrections(store: StudyStore, catalog: WordCatalog, today: Long) = store.transaction {
    for (id in catalog.correctedIds) {
        val state = store.state(id)
        val waiting = store.relearn(id)
        // 배운 적이 없는 단어는 알리지 않고 바뀐다.
        val known = state?.correction ?: waiting?.correction ?: continue
        val number = catalog.correction(id)
        if (number <= known) continue

        val kinds = catalog.correctedKinds(id, known)
        val answeredToday = AnswerSource.entries.any { store.hasAnswer(id, today, it) }
        store.saveRelearn(
            RelearnWord(
                wordId = id,
                correction = number,
                meaning = CorrectionKind.MEANING in kinds || waiting?.meaning == true,
                reading = CorrectionKind.READING in kinds || waiting?.reading == true,
                fromDay = waiting?.fromDay ?: if (answeredToday) today + 1 else today,
            ),
        )
        store.removeState(id)
        store.removePostponed(store.postponed().filter { it.wordId == id }.map { it.id })
    }
}
