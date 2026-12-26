package ru.n08i40k.recap.core.text

object StopWords {
    private val RUSSIAN =
        """
        а без более больше будет будто буду будем будешь бы был была были было быть в вам вами вас ваш ваша
        ваше ваши ведь весь вид вместо во вообще вот вроде все всегда всего всем всеми всех всю вся всё вы
        где да даже дак де для до долго его ее ей ему если есть еще ещё же за зачем здесь и из или им ими
        иногда их к каждый как какая какие какой какую ко когда которая которого которое которой которую
        который которые которых кроме кстати кто кого куда ладно ли либо лишь лучше между меня мне мной
        много может можно можешь могу мой моя мое мои мы на над надо нам нами нас наш наша наше наши не него
        нее ней некоторые нельзя нет неё ни нибудь ниже никогда никто ним ними них ничего но ну нужно о об
        один одна одно однако около он она они оно от очень перед по под пока после потом потому почему
        почти при про просто прям прямо раз разве с сам сама сами само сделать себе себя сейчас скорее со
        совсем так такая также такие такое такой там тебе тебя тем теперь тип типа то тобой тогда того тоже
        той только том тому тот тут ты уж уже у хоть хотя чего чей чем через что чтоб чтобы чуть чье чья эта
        эти этим этих это этого этой этом этому этот эту я вон туда сюда оттуда отсюда откуда щас ща че чо
        шо тк тд тп мб кто-то что-то как-то где-то когда-то какой-то какая-то какие-то какое-то почему-то
        куда-то кое-что все-таки
        """

    private val ENGLISH =
        """
        a about after again all also am an and any are aren't as at be because been before being but by can
        can't could couldn't did didn't do does doesn't doing don't down each even few for from further get
        got had has have having he her here hers him his how i i'd i'll i'm i've if in into is isn't it it's
        its just let let's like me more most my no nor not now of off on once one only or other our out over
        own really same she should so some still such than that that's the their them then there there's
        these they they're this those through to too under until up us very was wasn't we we're well were
        what what's when where which while who whom why will with won't would wouldn't yes you you're your
        yours im dont cant thats u ur
        """

    private val WORDS: Set<String> =
        (RUSSIAN + ENGLISH)
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .mapTo(HashSet()) { it.replace('ё', 'е') }

    operator fun contains(word: String): Boolean =
        word in WORDS
}
