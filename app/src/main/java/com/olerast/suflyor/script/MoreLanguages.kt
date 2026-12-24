package com.olerast.suflyor.script

import java.util.Locale

/**
 * Word rules of the languages that came with tinyasr's models: alphabets with spaces between words, so [WordNorm] fits
 * them all and only the lists differ. The lists hold what matters for following a script, not a whole grammar.
 */
internal object MoreLanguages {
    /** Serbian is written in both alphabets: everything is compared in the Latin one. */
    private val SERBIAN: Map<Char, String> = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'ђ' to "đ", 'е' to "e", 'ж' to "ž", 'з' to "z", 'и' to "i",
        'ј' to "j", 'к' to "k", 'л' to "l", 'љ' to "lj", 'м' to "m", 'н' to "n", 'њ' to "nj", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'ћ' to "ć", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "č", 'џ' to "dž", 'ш' to "š",
    )

    val UK = WordNorm(
        code = "uk",
        locale = Locale.forLanguageTag("uk"),
        stop = """
            і й та а але або чи що як у в на з із зі до від для про за по під над при без через між не ні це цей ця
            ці той те ті є був була було були бути я ти він вона воно ми ви вони мене мені його її їх нам вам нас
            вас мій моя свій своя так же ж б би вже ще лише тільки коли де який яка яке які якщо щоб дуже також
        """,
        fillers = "е ем мм гм хм",
        softFillers = "ну от значить типу ось",
        numberWords = """
            нуль один одна одне два дві три чотири п'ять шість сім вісім дев'ять десять одинадцять дванадцять
            тринадцять чотирнадцять п'ятнадцять шістнадцять сімнадцять вісімнадцять дев'ятнадцять двадцять тридцять
            сорок п'ятдесят шістдесят сімдесят вісімдесят дев'яносто сто двісті триста чотириста п'ятсот шістсот
            сімсот вісімсот дев'ятсот тисяча тисячі тисяч мільйон мільйони мільйонів мільярд кома відсоток відсотків
        """,
        abbreviations = "ст вул р рр ім др проф напр тис млн грн с",
        conjunctions = """
            і й та а але або що щоб бо тому якщо коли де як який яка які хоча поки однак
        """,
        script = Character.UnicodeScript.CYRILLIC,
        ignored = "'’ʼ`",
    )

    val BE = WordNorm(
        code = "be",
        locale = Locale.forLanguageTag("be"),
        stop = """
            і й ды а але або ці што як у ў на з са да ад для пра за па пад над пры без праз не ні гэта гэты гэтая
            гэтыя той тая тое тыя ёсць быў была было былі быць я ты ён яна яно мы вы яны мяне мне яго яе іх нам вам
            нас вас мой мая свой свая так жа ж б бы ўжо яшчэ толькі калі дзе які якая якое якія каб вельмі таксама
        """,
        fillers = "э эм мм гм хм",
        softFillers = "ну вось значыць",
        numberWords = """
            нуль адзін адна адно два дзве тры чатыры пяць шэсць сем восем дзевяць дзесяць адзінаццаць дванаццаць
            трынаццаць чатырнаццаць пятнаццаць шаснаццаць семнаццаць васемнаццаць дзевятнаццаць дваццаць трыццаць
            сорак пяцьдзясят шэсцьдзясят семдзесят восемдзесят дзевяноста сто дзвесце трыста чатырыста пяцьсот
            шэсцьсот семсот восемсот дзевяцьсот тысяча тысячы тысяч мільён мільёны мільёнаў мільярд коска працэнт
            працэнтаў
        """,
        abbreviations = "г гг вул ім др праф напр тыс млн руб с",
        conjunctions = """
            і ды а але або што каб бо таму калі дзе як які якая якія хоць пакуль аднак
        """,
        script = Character.UnicodeScript.CYRILLIC,
        ignored = "'’ʼ`",
    )

    val BG = WordNorm(
        code = "bg",
        locale = Locale.forLanguageTag("bg"),
        stop = """
            и а но или че да ли как какво в във на с със до от за по под над при без през между не ни това този тази
            тези онзи е съм си сме сте са беше бяха бил била било били бъде ще аз ти той тя то ние вие те ме ми му ѝ
            я го ги им се нас вас мой моя свой така вече още само когато където който която което които ако много
            също като
        """,
        fillers = "ъ ъъ ъм мм хм",
        softFillers = "ами значи нали де",
        numberWords = """
            нула един една едно два две три четири пет шест седем осем девет десет единадесет дванадесет тринадесет
            четиринадесет петнадесет шестнадесет седемнадесет осемнадесет деветнадесет единайсет дванайсет двайсет
            тридесет двадесет трийсет четиридесет петдесет шестдесет седемдесет осемдесет деветдесет сто двеста
            триста четиристотин петстотин шестстотин седемстотин осемстотин деветстотин хиляда хиляди милион милиона
            милиони милиард цяло процент процента
        """,
        abbreviations = "г гр ул проф др напр т.е лв стр",
        conjunctions = """
            и а но или че защото когато където който която които ако докато обаче затова като
        """,
        script = Character.UnicodeScript.CYRILLIC,
    )

    val SR = WordNorm(
        code = "sr",
        locale = Locale.forLanguageTag("sr"),
        stop = """
            i a ali ili da ne ni u na s sa iz od do za po pod nad pri bez kroz između o k je sam si smo ste su bio
            bila bilo bili biti će ću ćemo ćete ja ti on ona ono mi vi oni me mu joj ga ih im nas vas nam vam se moj
            moja svoj svoja to ovo ovaj ova ovi taj ta te tako već još samo kad kada koji koja koje kojih ako vrlo
            kao li bi šta gde ko uvek posle pre ove veoma takođe zbog nije
        """,
        fillers = "e em mm hm",
        softFillers = "pa znači ono ovaj",
        numberWords = """
            nula jedan jedna jedno dva dve dvije tri četiri pet šest sedam osam devet deset jedanaest dvanaest
            trinaest četrnaest petnaest šesnaest sedamnaest osamnaest devetnaest dvadeset trideset četrdeset pedeset
            šezdeset sedamdeset osamdeset devedeset sto dvesta dvesto dvjesto trista tristo četiristo petsto šesto
            sedamsto osamsto devetsto hiljada hiljade hiljadu tisuća tisuće milion miliona milijun milijuna
            milijarda zarez posto
        """,
        abbreviations = "dr mr prof g gđa npr itd tj ul din",
        conjunctions = """
            i a ali ili da jer kad kada gde koji koja koje ako dok međutim zato kao što
        """,
        script = Character.UnicodeScript.CYRILLIC,
        alsoLatin = true,
        transliterate = SERBIAN,
    )

    val HR = WordNorm(
        code = "hr",
        locale = Locale.forLanguageTag("hr"),
        stop = """
            i a ali ili da ne ni u na s sa iz od do za po pod nad pri bez kroz između o k je sam si smo ste su bio
            bila bilo bili biti će ću ćemo ćete ja ti on ona ono mi vi oni me mu joj ga ih im nas vas nam vam se moj
            moja svoj svoja to ovo ovaj ova ovi taj ta te tako već još samo kad kada koji koja koje kojih ako vrlo
            kao li bi što gdje tko uvijek poslije prije kako također zbog nije
        """,
        fillers = "e em mm hm",
        softFillers = "pa znači ono ovaj",
        numberWords = """
            nula jedan jedna jedno dva dve dvije tri četiri pet šest sedam osam devet deset jedanaest dvanaest
            trinaest četrnaest petnaest šesnaest sedamnaest osamnaest devetnaest dvadeset trideset četrdeset pedeset
            šezdeset sedamdeset osamdeset devedeset sto dvesta dvesto dvjesto trista tristo četiristo petsto šesto
            sedamsto osamsto devetsto hiljada hiljade hiljadu tisuća tisuće milion miliona milijun milijuna
            milijarda zarez posto
        """,
        abbreviations = "dr mr prof g gđa npr itd tj ul",
        conjunctions = """
            i a ali ili da jer kad kada gdje koji koja koje ako dok međutim zato kao što
        """,
    )

    val BS = WordNorm(
        code = "bs",
        locale = Locale.forLanguageTag("bs"),
        stop = """
            i a ali ili da ne ni u na s sa iz od do za po pod nad pri bez kroz između o k je sam si smo ste su bio
            bila bilo bili biti će ću ćemo ćete ja ti on ona ono mi vi oni me mu joj ga ih im nas vas nam vam se moj
            moja svoj svoja to ovo ovaj ova ovi taj ta te tako već još samo kad kada koji koja koje kojih ako vrlo
            kao li bi šta gdje ko uvijek poslije prije kako također zbog nije
        """,
        fillers = "e em mm hm",
        softFillers = "pa znači ono ovaj",
        numberWords = """
            nula jedan jedna jedno dva dve dvije tri četiri pet šest sedam osam devet deset jedanaest dvanaest
            trinaest četrnaest petnaest šesnaest sedamnaest osamnaest devetnaest dvadeset trideset četrdeset pedeset
            šezdeset sedamdeset osamdeset devedeset sto dvesta dvesto dvjesto trista tristo četiristo petsto šesto
            sedamsto osamsto devetsto hiljada hiljade hiljadu tisuća tisuće milion miliona milijun milijuna
            milijarda zarez posto
        """,
        abbreviations = "dr mr prof g gđa npr itd tj ul",
        conjunctions = """
            i a ali ili da jer kad kada gdje koji koja koje ako dok međutim zato kao što
        """,
    )

    val MK = WordNorm(
        code = "mk",
        locale = Locale.forLanguageTag("mk"),
        stop = """
            и а но или дека да ли како што во на со до од за по под над при без низ меѓу не ни ова овој оваа овие
            тоа тој таа тие е сум си сме сте се беше беа бил била било биле биде ќе јас ти ние вие ме ми му ѝ ја го
            ги им нас вас мој моја свој своја така веќе уште само кога каде кој која кое кои ако многу исто
        """,
        fillers = "е ем мм хм",
        softFillers = "па значи",
        numberWords = """
            нула еден една едно два две три четири пет шест седум осум девет десет единаесет дванаесет тринаесет
            четиринаесет петнаесет шеснаесет седумнаесет осумнаесет деветнаесет дваесет триесет четириесет педесет
            шеесет седумдесет осумдесет деведесет сто двесте триста илјада илјади милион милиони милијарда запирка
            процент проценти
        """,
        abbreviations = "г ул проф др мр на.пр итн т.е стр",
        conjunctions = """
            и а но или дека бидејќи кога каде кој која кои ако додека сепак затоа како што
        """,
        script = Character.UnicodeScript.CYRILLIC,
    )

    val SL = WordNorm(
        code = "sl",
        locale = Locale.forLanguageTag("sl"),
        stop = """
            in pa a ali ter da ne ni v na z s iz od do za po pod nad pri brez skozi med o k h je sem si sva smo ste
            so bil bila bilo bili biti bo bom bodo jaz ti on ona ono mi vi oni me mu ji ga jih jim nas vas nam vam
            se moj moja svoj svoja to ta te tega tako že še samo ko kje ki kdo kaj kot če zelo tudi kako lahko
        """,
        fillers = "e em mm hm",
        softFillers = "no torej pač",
        numberWords = """
            nič ena en eno dva dve tri štiri pet šest sedem osem devet deset enajst dvanajst trinajst štirinajst
            petnajst šestnajst sedemnajst osemnajst devetnajst dvajset trideset štirideset petdeset šestdeset
            sedemdeset osemdeset devetdeset sto dvesto tristo tisoč milijon milijona milijonov milijarda vejica
            odstotek odstotkov
        """,
        abbreviations = "dr mag prof g ga npr itd tj ul oz sv",
        conjunctions = """
            in pa ali da ker ko kje ki če dokler vendar zato kot saj ampak
        """,
    )

    val PL = WordNorm(
        code = "pl",
        locale = Locale.forLanguageTag("pl"),
        stop = """
            i a ale lub albo oraz że żeby jak co w we na z ze do od dla o za po pod nad przy bez przez między nie
            ani to ten ta te tego tej tych tym jest są był była było były być będzie ja ty on ona ono my wy oni one
            mnie mi go jej ich im nam wam nas was się mój moja swój swoja tak już jeszcze tylko kiedy gdzie który
            która które których jeśli bardzo także też czy by
        """,
        fillers = "e y yy em ym mm hm",
        softFillers = "no więc znaczy wiesz",
        numberWords = """
            zero jeden jedna jedno dwa dwie trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście
            dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście
            dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt
            dziewięćdziesiąt sto dwieście trzysta czterysta pięćset sześćset siedemset osiemset dziewięćset tysiąc
            tysiące tysięcy milion miliony milionów miliard przecinek procent
        """,
        abbreviations = "dr mgr inż prof p np itd itp tzn tj ul r w godz zł św",
        conjunctions = """
            i a ale lub albo oraz że żeby bo ponieważ kiedy gdy gdzie który która które jeśli chociaż dlatego więc
            jak
        """,
        foldMap = mapOf('ł' to 'l'),
    )

    val CS = WordNorm(
        code = "cs",
        locale = Locale.forLanguageTag("cs"),
        stop = """
            a i ale nebo že aby jak co v ve na z ze do od pro o za po pod nad při bez přes mezi k ke s se si ne ani
            to ten ta ty tento tato toto je jsou jsem jsi jsme jste byl byla bylo byli být bude já on ona ono my vy
            oni mě mi ho jí jich jim nám vám nás vás můj moje svůj svoje tak už ještě jen když kde který která které
            kteří jestli pokud velmi také by
        """,
        fillers = "e ehm em mm hm",
        softFillers = "no takže prostě jako",
        numberWords = """
            nula jeden jedna jedno dva dvě tři čtyři pět šest sedm osm devět deset jedenáct dvanáct třináct čtrnáct
            patnáct šestnáct sedmnáct osmnáct devatenáct dvacet třicet čtyřicet padesát šedesát sedmdesát osmdesát
            devadesát sto stě sta tisíc tisíce milion miliony milionů miliarda celá procent procenta
        """,
        abbreviations = "dr mgr ing prof p např atd tzn tj ul č kč sv",
        conjunctions = """
            a i ale nebo že aby protože když kde který která které pokud ačkoli proto takže jak
        """,
    )

    val SK = WordNorm(
        code = "sk",
        locale = Locale.forLanguageTag("sk"),
        stop = """
            a i aj ale alebo že aby ako čo v vo na z zo do od pre o za po pod nad pri bez cez medzi k ku s so sa si
            nie ani to ten tá tie tento táto toto je sú som sme ste bol bola bolo boli byť bude ja ty on ona ono my
            vy oni ma mi ho jej ich im nám vám nás vás môj moja svoj svoja tak už ešte len keď kde ktorý ktorá ktoré
            ktorí ak veľmi tiež by
        """,
        fillers = "e ehm em mm hm",
        softFillers = "no takže proste akože",
        numberWords = """
            nula jeden jedna jedno dva dve tri štyri päť šesť sedem osem deväť desať jedenásť dvanásť trinásť
            štrnásť pätnásť šestnásť sedemnásť osemnásť devätnásť dvadsať tridsať štyridsať päťdesiat šesťdesiat
            sedemdesiat osemdesiat deväťdesiat sto dvesto tristo tisíc tisíce milión milióny miliónov miliarda celá
            percent percento
        """,
        abbreviations = "dr mgr ing prof p napr atď tzn tj ul č sv",
        conjunctions = """
            a i aj ale alebo že aby pretože keď kde ktorý ktorá ktoré ak hoci preto takže ako
        """,
    )

    val RO = WordNorm(
        code = "ro",
        locale = Locale.forLanguageTag("ro"),
        stop = """
            și şi sau dar iar că să ca ce în din de la pe cu fără pentru prin între după până nu nici mai foarte un
            o unui unei al a ai ale lui este e sunt era erau fi fost are au am avea va vor eu tu el ea noi voi ei
            ele mă te îl îi se ne vă le lor meu mea său sa acest această acesta aceasta acel acea care când unde cum
            dacă doar deja încă tot s n l i m
        """,
        fillers = "ă ăă îî mm hm",
        softFillers = "deci adică păi gen",
        numberWords = """
            zero unu una doi două trei patru cinci șase şase șapte şapte opt nouă zece unsprezece doisprezece
            treisprezece paisprezece cincisprezece șaisprezece șaptesprezece optsprezece nouăsprezece douăzeci
            treizeci patruzeci cincizeci șaizeci șaptezeci optzeci nouăzeci sută sute mie mii milion milioane
            miliard miliarde virgulă procent
        """,
        abbreviations = "dr ing prof dl dna d-na nr str ex etc lei sf",
        conjunctions = """
            și şi sau dar iar că să pentru când unde care dacă deși deoarece însă deci cum
        """,
        charMap = mapOf('ş' to 'ș', 'ţ' to 'ț'),
    )

    val EL = WordNorm(
        code = "el",
        locale = Locale.forLanguageTag("el"),
        stop = """
            και κι η ο το τα οι τον την της του των τις τους ένα ένας μια μία σε στο στη στην στον στα στις στους με
            από για ως προς κατά μετά πριν χωρίς δεν μη μην να θα ότι πως που αν είναι ήταν είμαι είσαι έχει έχουν
            έχω εγώ εσύ αυτός αυτή αυτό αυτά αυτές εμείς εσείς μου σου μας σας τι όταν όπου όπως πολύ πιο μόνο ήδη
            ακόμα ή αλλά όμως
        """,
        fillers = "ε εε μμ χμ",
        softFillers = "λοιπόν δηλαδή βασικά ρε",
        numberWords = """
            μηδέν ένα ένας μία δύο δυο τρία τρεις τέσσερα τέσσερις πέντε έξι επτά εφτά οκτώ οχτώ εννέα εννιά δέκα
            έντεκα δώδεκα δεκατρία είκοσι τριάντα σαράντα πενήντα εξήντα εβδομήντα ογδόντα ενενήντα εκατό εκατόν
            διακόσια τριακόσια χίλια χιλιάδες εκατομμύριο εκατομμύρια δισεκατομμύριο κόμμα τοις
        """,
        abbreviations = "κ κα δρ π.χ πχ κ.λπ κλπ κ.ά αρ σελ",
        conjunctions = """
            και κι ή αλλά όμως ότι πως γιατί επειδή όταν όπου που αν ενώ ώστε όπως λοιπόν
        """,
        script = Character.UnicodeScript.GREEK,
        foldMap = mapOf('ς' to 'σ'),
    )

    val DA = WordNorm(
        code = "da",
        locale = Locale.forLanguageTag("da"),
        stop = """
            og eller men at som det den de en et i på af for med til fra om er var har havde blev bliver være ikke
            jeg du han hun vi dem mig dig ham hende os jer sig min din sin vores her der så også kun når hvor hvad
            nu efter ud op kan vil skal
        """,
        fillers = "øh øhm hm mm æh",
        softFillers = "altså ligesom jo jamen",
        numberWords = """
            nul en et to tre fire fem seks syv otte ni ti elleve tolv tretten fjorten femten seksten sytten atten
            nitten tyve tredive fyrre halvtreds tres halvfjerds firs halvfems hundrede tusind tusinde million
            millioner milliard komma procent
        """,
        abbreviations = "dr prof hr fr bl.a f.eks feks osv mm m.m ca nr kl kr",
        conjunctions = """
            og men eller for at som når mens fordi selvom så derfor hvis
        """,
        foldMap = mapOf('ø' to 'o', 'æ' to 'e'),
    )

    val NO = WordNorm(
        code = "no",
        locale = Locale.forLanguageTag("no"),
        stop = """
            og eller men at som det den de en et ei i på av for med til fra om er var har hadde ble blir være ikke
            jeg du han hun vi dere dem meg deg ham henne oss seg min din sin vår her der så også bare når hvor hva
            nå etter ut opp kan vil skal
        """,
        fillers = "eh øh hm mm",
        softFillers = "altså liksom jo",
        numberWords = """
            null en et to tre fire fem seks sju syv åtte ni ti elleve tolv tretten fjorten femten seksten sytten
            atten nitten tjue tretti førti femti seksti sytti åtti nitti hundre tusen million millioner milliard
            komma prosent
        """,
        abbreviations = "dr prof hr fr bl.a f.eks feks osv mm m.m ca nr kl kr",
        conjunctions = """
            og men eller for at som når mens fordi selv så derfor hvis
        """,
        foldMap = mapOf('ø' to 'o', 'æ' to 'e'),
    )

    val IS = WordNorm(
        code = "is",
        locale = Locale.forLanguageTag("is"),
        stop = """
            og eða en að sem það sá sú þau þeir þær í á af fyrir með til frá um er var eru voru hefur hafa hafði
            verið vera ekki ég þú hann hún við þið mig mér þig þér honum henni okkur ykkur sig sér minn mín sinn sín
            hér þar svo líka bara þegar hvar hvað nú eftir upp út ef mjög þessi þetta því
        """,
        fillers = "uh hm mm eh",
        softFillers = "sko hérna jæja",
        numberWords = """
            núll einn ein eitt tveir tvær tvö þrír þrjár þrjú fjórir fjórar fjögur fimm sex sjö átta níu tíu ellefu
            tólf þrettán fjórtán fimmtán sextán sautján átján nítján tuttugu þrjátíu fjörutíu fimmtíu sextíu sjötíu
            áttatíu níutíu hundrað þúsund milljón milljónir milljarður komma prósent
        """,
        abbreviations = "dr prof hr fr t.d td o.s.frv osfrv ca nr kl kr",
        conjunctions = """
            og en eða að sem þegar meðan því þótt svo ef
        """,
        foldMap = mapOf('ð' to 'd', 'þ' to 't', 'æ' to 'e'),
    )

    val AF = WordNorm(
        code = "af",
        locale = Locale.forLanguageTag("af"),
        stop = """
            die 'n n en of maar dat wat hierdie daardie van in op aan met vir deur by na uit om oor as dan nie geen
            is was word het had sal kan ek jy u hy sy ons julle hulle my jou hom haar hul se hier daar ook nog al
            wel so te baie wanneer waar
        """,
        fillers = "eh uh uhm hm mm",
        softFillers = "nou dus ja nè",
        numberWords = """
            nul een twee drie vier vyf ses sewe agt nege tien elf twaalf dertien veertien vyftien sestien sewentien
            agtien negentien twintig dertig veertig vyftig sestig sewentig tagtig negentig honderd duisend miljoen
            miljard komma persent
        """,
        abbreviations = "mnr mev dr prof bv ens nr bl ca",
        conjunctions = """
            en maar of want omdat dat as toen terwyl dus hoewel sodat wat
        """,
    )

    val FI = WordNorm(
        code = "fi",
        locale = Locale.forLanguageTag("fi"),
        stop = """
            ja tai mutta että on ei oli olivat ovat olla ollut ole se ne tämä nämä tuo hän he minä sinä me te minun
            sinun hänen meidän teidän heidän niiden sen siitä siinä sitä kun jos kuin niin myös vain jo vielä joka
            jotka jossa jonka mikä mitä missä nyt sitten hyvin kanssa ennen jälkeen eivät en et kuten
        """,
        fillers = "öö ööm hmm mm äh",
        softFillers = "niinku tota siis no",
        numberWords = """
            nolla yksi kaksi kolme neljä viisi kuusi seitsemän kahdeksan yhdeksän kymmenen yksitoista kaksitoista
            kolmetoista neljätoista viisitoista kaksikymmentä kolmekymmentä neljäkymmentä viisikymmentä
            kuusikymmentä seitsemänkymmentä kahdeksankymmentä yhdeksänkymmentä sata sataa tuhat tuhatta miljoona
            miljoonaa miljardi pilkku prosenttia prosentti
        """,
        abbreviations = "esim jne mm ym yms nro klo prof tri ns",
        conjunctions = """
            ja tai mutta että koska kun jos joka jotka vaikka sillä kuin joten
        """,
    )

    val HU = WordNorm(
        code = "hu",
        locale = Locale.forLanguageTag("hu"),
        stop = """
            a az és vagy de hogy ha mint is nem sem van vannak volt voltak lesz lenni egy ez ezt ezek azt azok én te
            ő mi ti ők engem nekem neki nekünk nekik minket meg el ki be fel le már még csak mikor amikor hol ahol
            aki ami amely amelyek akik nagyon így úgy majd most után előtt között szerint által
        """,
        fillers = "öö öm hm mm ö",
        softFillers = "szóval hát ugye tehát",
        numberWords = """
            nulla egy kettő két három négy öt hat hét nyolc kilenc tíz tizenegy tizenkettő tizenhárom tizennégy
            tizenöt húsz huszonegy harminc negyven ötven hatvan hetven nyolcvan kilencven száz kétszáz ezer millió
            milliárd egész százalék
        """,
        abbreviations = "dr prof pl stb kb ill u n ún ft sz",
        conjunctions = """
            és vagy de hogy ha mert mint amikor ahol aki ami amely mivel bár ezért tehát
        """,
    )

    val ET = WordNorm(
        code = "et",
        locale = Locale.forLanguageTag("et"),
        stop = """
            ja või aga et on ei oli olid olla olnud ole see need tema ta nad mina ma sina sa meie me teie te minu
            sinu nende selle seda kui siis nagu ka ainult juba veel kes mis mida kus nüüd väga koos enne pärast ning
            kuid oma seal siin millal
        """,
        fillers = "ee mm hmm õõ",
        softFillers = "noh nagu tähendab",
        numberWords = """
            null üks kaks kolm neli viis kuus seitse kaheksa üheksa kümme üksteist kaksteist kolmteist neliteist
            viisteist kakskümmend kolmkümmend nelikümmend viiskümmend kuuskümmend seitsekümmend kaheksakümmend
            üheksakümmend sada tuhat miljon miljonit miljard koma protsenti protsent
        """,
        abbreviations = "nt jne lk nr dr prof hr pr u ca",
        conjunctions = """
            ja või aga et sest kui kes mis kuigi ning kuid nagu seega
        """,
    )

    val ID = WordNorm(
        code = "id",
        locale = Locale.forLanguageTag("id"),
        stop = """
            dan atau tetapi tapi yang di ke dari untuk dengan pada dalam oleh tentang sebagai ini itu tidak bukan
            jangan adalah ada akan sudah telah sedang bisa dapat harus saya aku kamu anda dia ia kami kita mereka
            nya juga hanya lagi masih jika kalau ketika saat karena seperti lebih sangat para sebuah seorang bahwa
        """,
        fillers = "eh em mm hmm anu",
        softFillers = "jadi nah kan sih",
        numberWords = """
            nol satu dua tiga empat lima enam tujuh delapan sembilan sepuluh sebelas belas puluh seratus ratus
            seribu ribu sejuta juta miliar koma persen
        """,
        abbreviations = "dr prof bpk ibu dll dsb no jl hlm rp",
        conjunctions = """
            dan atau tetapi tapi karena jika kalau ketika saat yang agar supaya sehingga namun bahwa
        """,
    )

    val MS = WordNorm(
        code = "ms",
        locale = Locale.forLanguageTag("ms"),
        stop = """
            dan atau tetapi tapi yang di ke dari daripada untuk dengan pada dalam oleh tentang sebagai ini itu tidak
            bukan jangan ialah adalah ada akan sudah telah sedang boleh dapat harus mesti saya aku awak anda dia ia
            kami kita mereka nya juga hanya sahaja lagi masih jika kalau apabila semasa kerana seperti lebih sangat
            para sebuah seorang bahawa
        """,
        fillers = "eh em mm hmm",
        softFillers = "jadi kan lah",
        numberWords = """
            kosong sifar satu dua tiga empat lima enam tujuh lapan sembilan sepuluh sebelas belas puluh seratus
            ratus seribu ribu sejuta juta bilion perpuluhan peratus
        """,
        abbreviations = "dr prof en pn dll dsb no jln hlm rm",
        conjunctions = """
            dan atau tetapi tapi kerana jika kalau apabila semasa yang agar supaya sehingga namun bahawa
        """,
    )

    val LT = WordNorm(
        code = "lt",
        locale = Locale.forLanguageTag("lt"),
        stop = """
            ir ar bet kad ne nei o į iš su be už po prie per ant apie nuo iki dėl tarp yra buvo bus būti esu esate
            aš tu jis ji mes jūs jie jos man tau jam jai mums jums jiems jo jų mano tavo savo tai tas ta šis ši šie
            tie taip jau dar tik kai kur kuris kuri kurie kurios jei labai pat kaip
        """,
        fillers = "e em mm hm",
        softFillers = "na žodžiu reiškia",
        numberWords = """
            nulis vienas viena du dvi trys keturi keturios penki penkios šeši šešios septyni aštuoni devyni dešimt
            vienuolika dvylika trylika keturiolika penkiolika dvidešimt trisdešimt keturiasdešimt penkiasdešimt
            šešiasdešimt septyniasdešimt aštuoniasdešimt devyniasdešimt šimtas šimtai tūkstantis tūkstančiai
            tūkstančių milijonas milijonai milijonų milijardas kablelis procentas procentų procentai
        """,
        abbreviations = "dr prof p pvz t.y ty ir kt t.t g m d nr",
        conjunctions = """
            ir ar bet kad nes kai kur kuris kuri kurie jei nors todėl kol kaip
        """,
    )

    val LV = WordNorm(
        code = "lv",
        locale = Locale.forLanguageTag("lv"),
        stop = """
            un vai bet ka ne nav es tu viņš viņa mēs jūs viņi viņas man tev viņam mums jums mani savu savs šis šī
            šie tas tā tie tās ir bija būs būt esmu esat no uz ar bez pie pēc par pa pirms līdz starp kā kad kur
            kurš kura kuri kas ja jau vēl tikai arī ļoti lai gan to
        """,
        fillers = "e em mm hm",
        softFillers = "nu tātad tipa",
        numberWords = """
            nulle viens viena divi divas trīs četri četras pieci piecas seši septiņi astoņi deviņi desmit
            vienpadsmit divpadsmit trīspadsmit divdesmit trīsdesmit četrdesmit piecdesmit sešdesmit septiņdesmit
            astoņdesmit deviņdesmit simts simti tūkstotis tūkstoši tūkstošu miljons miljoni miljonu miljards komats
            procents procenti procentu
        """,
        abbreviations = "dr prof piem utt u.c uc g nr lpp",
        conjunctions = """
            un vai bet ka jo kad kur kurš kura kuri ja lai kaut tāpēc kamēr kā
        """,
    )

    val AZ = WordNorm(
        code = "az",
        locale = Locale.forLanguageTag("az"),
        stop = """
            və ya amma lakin ki da də bu o bir ilə üçün kimi qədər sonra əvvəl deyil var yox idi olan olur olub mən
            sən biz siz onlar mənim sənin onun bizim sizin onların mənə ona onu bunu nə necə harada hansı kim əgər
            çox daha ən hər artıq hələ yalnız həm isə belə
        """,
        fillers = "ə əə mm hm",
        softFillers = "yəni deməli şey",
        numberWords = """
            sıfır bir iki üç dörd beş altı yeddi səkkiz doqquz on iyirmi otuz qırx əlli altmış yetmiş səksən doxsan
            yüz min milyon milyard vergül faiz
        """,
        abbreviations = "dr prof və.s vs məs c nömrə",
        conjunctions = """
            və ya amma lakin ki çünki əgər ona görə sonra həm isə
        """,
        foldMap = mapOf('ə' to 'e', 'ı' to 'i'),
    )

    val KA = WordNorm(
        code = "ka",
        locale = Locale.forLanguageTag("ka"),
        stop = """
            და ან მაგრამ რომ არ არა ვერ ნუ ეს ის იგი ისინი მე შენ ჩვენ თქვენ მას მათ მის მისი მათი ჩემი შენი არის
            იყო არიან იყვნენ იქნება აქვს თუ როგორ რა ვინ სად როცა როდესაც რომელიც რომელსაც რომლის როგორც მხოლოდ უკვე
            კიდევ ძალიან ასევე შემდეგ შორის მიერ ერთი კი
        """,
        fillers = "ეე ემ მმ ჰმ",
        softFillers = "ანუ ესე იგი ხო",
        numberWords = """
            ნული ერთი ორი სამი ოთხი ხუთი ექვსი შვიდი რვა ცხრა ათი თერთმეტი თორმეტი ცამეტი თოთხმეტი თხუთმეტი
            თექვსმეტი ჩვიდმეტი თვრამეტი ცხრამეტი ოცი ოცდაათი ორმოცი ორმოცდაათი სამოცი სამოცდაათი ოთხმოცი ოთხმოცდაათი
            ასი ორასი სამასი ათასი მილიონი მილიარდი მთელი პროცენტი
        """,
        abbreviations = "ე.ი მაგ და.ა.შ წ ქ",
        conjunctions = """
            და ან მაგრამ რომ რადგან თუ როცა როდესაც სადაც რომელიც ხოლო ამიტომ
        """,
        script = Character.UnicodeScript.GEORGIAN,
    )

    val HY = WordNorm(
        code = "hy",
        locale = Locale.forLanguageTag("hy"),
        stop = """
            և եւ ու կամ բայց որ չէ չի ոչ է են եմ ես ենք եք էր էին եղել լինել այս այդ այն սա դա նա նրանք դու մենք
            դուք ինձ քեզ նրան մեզ ձեզ նրա իր իմ քո մեր ձեր նրանց մեկ մի մեջ վրա հետ համար մասին առանց մինչև երբ
            որտեղ ինչ ինչպես ով եթե շատ միայն արդեն դեռ նաև ավելի պետք կա
        """,
        fillers = "ը ըը մմ հմ",
        softFillers = "դե ուրեմն այսինքն",
        numberWords = """
            զրո մեկ երկու երեք չորս հինգ վեց յոթ ութ ինը ինն տասը տասնմեկ տասներկու տասներեք տասնչորս տասնհինգ քսան
            երեսուն քառասուն հիսուն վաթսուն յոթանասուն ութսուն իննսուն հարյուր հազար միլիոն միլիարդ ամբողջ տոկոս
        """,
        abbreviations = "թ դր պրոֆ օր",
        conjunctions = """
            և եւ ու կամ բայց որ որովհետև քանի երբ որտեղ եթե թեև ուստի իսկ
        """,
        script = Character.UnicodeScript.ARMENIAN,
        ignored = "՛՜՞՚",
    )
}
