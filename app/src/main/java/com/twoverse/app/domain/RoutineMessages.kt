package com.twoverse.app.domain

import kotlin.random.Random

/**
 * The words of routine notifications. Every (topic, style) pair holds several lines and
 * one is chosen at random each time, never the same line twice in a row.
 * "{title}" is replaced by the reminder's name.
 */
object RoutineMessages {
    /** Topic names a reminder title can be matched to, in the order they are tried. */
    private val keywords = listOf(
        "water" to listOf("water", "drink", "hydrat", "thanni", "juice"),
        "breakfast" to listOf("breakfast", "tiffin", "morning meal"),
        "lunch" to listOf("lunch"),
        "dinner" to listOf("dinner", "supper"),
        "medicine" to listOf("medicine", "medicin", "pill", "tablet", "vitamin", "meds", "dose"),
        "exercise" to listOf("exercise", "workout", "gym", "yoga", "stretch", "run", "fitness"),
        "walk" to listOf("walk", "steps", "jog"),
        "wake" to listOf("wake", "alarm", "get up"),
        "sleep" to listOf("sleep", "bed", "good night", "goodnight", "nap"),
        "teeth" to listOf("teeth", "brush", "floss"),
        "skincare" to listOf("skin", "face", "sunscreen", "moistur"),
        "study" to listOf("study", "homework", "revise", "learn", "read", "exam", "class"),
        "break" to listOf("break", "rest", "eyes", "posture", "relax"),
        "food" to listOf("eat", "food", "meal", "snack", "fruit"),
    )

    val topics: List<String> get() = library.keys.map { it.first }.distinct()

    fun topicFor(title: String): String {
        val lower = title.lowercase()
        return keywords.firstOrNull { (_, words) -> words.any { it in lower } }?.first ?: "general"
    }

    /**
     * One line for the notification. [avoid] is the line used last time. Falls back from
     * the topic to general lines of the same style, and then to funny ones.
     */
    fun pick(title: String, style: String, avoid: String = "", random: Random = Random.Default): String {
        val topic = topicFor(title)
        val pool = (library[topic to style] ?: library["general" to style] ?: library.getValue("general" to "funny"))
            .map { it.replace("{title}", title.trim().ifEmpty { "your reminder" }) }
        val fresh = pool.filter { it != avoid }.ifEmpty { pool }
        return fresh[random.nextInt(fresh.size)]
    }

    private val library: Map<Pair<String, String>, List<String>> by lazy {
        raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && '|' in it }
            .map { it.split('|', limit = 3) }.filter { it.size == 3 }
            .groupBy({ it[0] to it[1] }, { it[2] })
    }

    // topic|style|message
    private val raw = """
water|funny|Dei! Plant kooda water kudikkum. Nee enna cactus ah? 🌵
water|funny|Water kudichiya? Illana battery low aagidum 😂
water|funny|Your body is not a desert! Drink water 💧
water|funny|Thanni kudu boss! 😂
water|funny|Kidney: "Bro, oru glass water kudunga please" 🥤
water|cute|Sip sip hooray! A little water for my favourite human 💧
water|cute|Your water bottle misses you. Go say hi 🥹
water|cute|Tiny reminder: one glass of water, one big smile 😊
water|romantic|Stay hydrated, my love. I need you glowing and healthy 💘
water|romantic|Drink some water for me? Nothing is more precious than you 💕
water|romantic|A glass of water, then a thought of me. Deal? 😘
water|savage|You are 70 percent water and still forgetting to drink it? Impressive 😈
water|savage|Coffee is not water. Drink actual water 🙄
water|savage|Dry skin, dry jokes, dry throat. Pick a different life. Drink water 😏
water|caring|Please drink some water, dear. Your body is working hard for you 🤗
water|caring|A glass of water now will make the rest of your day easier 💙
water|caring|Take a sip. Small habits look after big dreams 🌿
water|motivational|Hydrate to dominate! One glass at a time 💪
water|motivational|Every glass is a win. Go get it 🏆
water|motivational|Champions drink water. Be a champion 🥇
breakfast|funny|Breakfast skip pannadha! Empty stomach la attitude mattum varum 😂
breakfast|funny|Phone charge panra... unakku food charge venama? 🤣
breakfast|funny|Idli is waiting. Don't leave it on read 🍽️
breakfast|cute|Good morning! Your tummy says it is breakfast o'clock 🍳
breakfast|cute|A little breakfast makes the whole day softer 🥞
breakfast|romantic|Eat your breakfast, my love. I want you strong for every adventure 💘
breakfast|romantic|Breakfast first, then take over the world. I'm cheering for you 🥰
breakfast|savage|Skipping breakfast and then complaining about headaches? Bold 😈
breakfast|savage|Your 'I'll eat later' has a 0 percent success rate 🙄
breakfast|caring|Please eat something before you start your day. You matter 🤗
breakfast|caring|A good breakfast now, a happier you later 💙
breakfast|motivational|Fuel up! Big days start with a good breakfast 💪
breakfast|motivational|Eat like a champion, work like one too 🏆
lunch|funny|Lunch time! Biryani kaathu irukku, nee enga irukka? 😂
lunch|funny|Meetings can wait, your stomach cannot. Saapdu! 🍱
lunch|funny|Hunger is not a personality. Go eat lunch 🤣
lunch|cute|Lunch break! Your tummy is doing little happy flips 🍱
lunch|cute|Time for yummies. Eat slowly and enjoy 🍛
lunch|romantic|Eat your lunch, love. I'd feed you myself if I could 💘
lunch|romantic|Lunch date with your plate. Think of me between bites 💕
lunch|savage|Work will still be there. Your energy won't if you skip lunch 😈
lunch|savage|Running on coffee again? Eat a real lunch 🙄
lunch|caring|Please have your lunch on time, dear. You deserve a proper meal 🤗
lunch|caring|Pause, sit down and eat. The day can wait ten minutes 💙
lunch|motivational|A strong afternoon starts with a good lunch 💪
lunch|motivational|Refuel, reset, win the rest of the day 🏆
dinner|funny|Dinner time! Don't let Swiggy be your only friend tonight 😂
dinner|funny|Dinner ku ippove ready aagu, illana midnight la fridge kitta pesuva 🤣
dinner|funny|Your stomach just sent a formal complaint. Please eat dinner 🍽️
dinner|cute|Dinner time! Warm food, cosy mood 🍲
dinner|cute|Plate, spoon, you. A perfect little dinner date 🥰
dinner|romantic|Have your dinner, love. Wish I was eating with you tonight 💘
dinner|romantic|Candle or no candle, dinner with you is my favourite 🕯️
dinner|savage|Skipping dinner then raiding the kitchen at 1 AM? Classic 😈
dinner|savage|Don't make 'I'm not hungry' your whole personality 🙄
dinner|caring|Please eat a proper dinner and then rest. You've done enough today 🤗
dinner|caring|A warm meal is the best way to end a long day 💙
dinner|motivational|You worked hard today. Fuel up for tomorrow 💪
dinner|motivational|Finish the day strong. Eat well, sleep well 🏆
food|funny|Phone charge panra... unakku food charge venama? 🤣
food|funny|Saapteengala? Illana biscuit-ah vitta yaarum illa 😂
food|cute|Snack o'clock! Something yummy for you 🍎
food|cute|Feed the tummy, feed the happy 🍪
food|romantic|Eat something, love. I can't have you running on empty 💘
food|savage|Fasting is not a lifestyle if you only forgot. Eat 😈
food|caring|Please eat something, even a little. Your body needs it 🤗
food|motivational|Good food, good mood, good day. Eat up 💪
medicine|funny|Medicine neram! Mathirai saapdama irundha, doctor kitta naan sollidven 😂
medicine|funny|Your pills are not decorations. Take them 💊
medicine|cute|Little pill, big health. Time to take it 💊
medicine|cute|Medicine time! Sip of water, pill goes down, high five ✋
medicine|romantic|Take your medicine, my love. I need you healthy for forever 💘
medicine|romantic|Your health is my favourite thing. Please take your dose 💕
medicine|savage|Forgetting medicine is not a skill. Take it 😈
medicine|savage|You remembered the meme but not the medicine? Priorities 🙄
medicine|caring|Please don't forget your medicine, dear. I worry about you 🤗
medicine|caring|On time, every time. Take your medicine now 💙
medicine|motivational|Consistency heals. Take your medicine and keep going 💪
medicine|motivational|Small dose, big discipline. You've got this 🏆
exercise|funny|Sofa unakku permanent address illa. Ezhundhuru! 😂
exercise|funny|Your body: "Please update my software." Go exercise 🤣
exercise|funny|Muscle is calling. Ignoring it won't help 💪
exercise|cute|Wiggle time! A little move makes the whole day happy 🕺
exercise|cute|Stretch like a sleepy kitten, then do a few more 🐱
exercise|romantic|Go move your body, love. I want you strong and happy beside me 💘
exercise|romantic|Sweat now, cuddle later. Deal? 😘
exercise|savage|The couch will still be there. Your biceps might not 😈
exercise|savage|Your 'I'll start tomorrow' is old. Start today 🙄
exercise|caring|A little exercise will make you feel lighter and brighter 🤗
exercise|caring|Even ten minutes counts. Be kind to your body 💙
exercise|motivational|Show up for yourself. Workout time 🔥
exercise|motivational|You don't have to be great to start, but you have to start 💪
walk|funny|Walk pogalam! Steps count irukku, unakku bore adikkala? 🚶😂
walk|funny|Your legs have a LinkedIn profile saying 'open to work'. Walk! 🤣
walk|cute|A little walk, a little sunshine, a lot of smile 🌤️
walk|cute|Time for a stroll! Even a tiny one counts 🐾
walk|romantic|Take a walk and think of me. I'll be thinking of you 💘
walk|romantic|Wish I could walk with you. Step out for a bit? 💕
walk|savage|Your chair has taken the shape of you. Go walk 😈
walk|caring|A short walk will clear your mind and your heart 🤗
walk|motivational|One step at a time. Go get today's steps 👟
walk|motivational|Move now, thank yourself later 💪
sleep|funny|Instagram-ku good night sollitu, ippo nee thoongu! 😂
sleep|funny|Midnight scientist ah maaradha. Poi thoongu! 🌙
sleep|funny|Phone-ku charge pottaachu. Unakkum charge venum, thoongu 🔋
sleep|cute|Sleepy time! Blanket mode on 🛌
sleep|cute|Close your eyes, little star. Good night ✨
sleep|romantic|Good night, my love. Dream of us 💘
sleep|romantic|Sleep well. I'll be in your dreams, as usual 😘
sleep|savage|It's late. Nothing you scroll now will change your life 😈
sleep|savage|Future you hates present you for staying up. Sleep 🙄
sleep|caring|Please rest now, dear. You've done enough for today 🤗
sleep|caring|A good night's sleep is the best medicine 💙
sleep|motivational|Winners recover. Sleep now, shine tomorrow 💪
sleep|motivational|Rest is part of the plan. Go to bed 🏆
wake|funny|Ezhundhuru! Bed unakku pension kudukkala 😂
wake|funny|Alarm: "I'm tired of being ignored." Get up! 🤣
wake|cute|Good morning, sunshine! Rise and shine 🌞
wake|cute|Open your eyes, little one. A brand-new day is waiting 🐣
wake|romantic|Good morning, my love. Waking up to the thought of you 💘
wake|romantic|Rise and shine, beautiful. Today is better with you in it 🌹
wake|savage|The snooze button doesn't love you. Get up 😈
wake|caring|Good morning, dear. Take it slow and start gently 🤗
wake|motivational|New day, new chances. Up you get 💪
wake|motivational|Win the morning, win the day 🏆
teeth|funny|Pal thechiya? Illana dentist unakku new car vaanguvaar 😂
teeth|funny|Brush your teeth! Even your mirror can smell the truth 🤣
teeth|cute|Brush brush brush, sparkly smile time 🪥
teeth|cute|Two minutes of scrubbing, a lifetime of grins 😁
teeth|romantic|Fresh breath, fresh smile. I love your smile 💘
teeth|savage|Your breath has entered the chat. Brush 😈
teeth|caring|Please brush your teeth, dear. Your smile deserves care 🤗
teeth|motivational|Healthy habits start here. Brush and shine 💪
skincare|funny|Moisturiser ippo pottaa, loan vaanga venam later 😂
skincare|funny|Your face deserves better than dust and regret. Skincare! 🤣
skincare|cute|Skincare time! Glow glow glow ✨
skincare|cute|Pat pat pat. Your cheeks say thank you 🧴
skincare|romantic|Take care of that lovely face. I adore it 💘
skincare|savage|Sunscreen is cheaper than regret. Apply it 😈
skincare|caring|A little skincare is a little self-care. You deserve it 🤗
skincare|motivational|Consistency makes you glow. Do your routine 💪
study|funny|Padi da! Marks varadhu, memes paathaala 😂
study|funny|Your books are not paperweights. Open one 📚🤣
study|cute|Study time! Little by little, you're getting smarter 📖
study|cute|One chapter, one cup of tea, one proud you ☕
study|romantic|Study hard, love. I'm so proud of you 💘
study|savage|Scrolling is not studying. Open the book 😈
study|caring|Take it one step at a time, dear. You can do this 🤗
study|motivational|Focus now, celebrate later. Time to study 🎯
study|motivational|Every page is progress. Keep going 💪
break|funny|Break edu! Computer ku mattum rest illa, unakkum venum 😂
break|funny|Your spine is sending SOS. Stand up and stretch 🤣
break|cute|Tiny break! Blink, stretch, smile 🌸
break|cute|Rest your eyes and wiggle your toes 👀
break|romantic|Take a break and think of me for a second 💘
break|savage|Hustle culture can't fix a back that hurts. Take a break 😈
break|caring|Please rest for a few minutes. Your body will thank you 🤗
break|caring|Look away from the screen. Breathe. You're doing well 💙
break|motivational|Rest is productive. Recharge and come back stronger 💪
break|motivational|A two-minute pause now saves your whole afternoon. Take it 🌿
break|romantic|Close your eyes for a minute and picture us together 💞
break|savage|Your screen will survive without you for five minutes. Go 😈
food|caring|Even a few bites help. Please eat something, dear 💙
food|motivational|Fuel the machine. Great things need energy 🔥
food|romantic|Eat well, love. A happy tummy makes a happy you 😘
food|savage|Hangry is not a personality. Eat something 🙄
skincare|caring|Be gentle with your skin tonight. You deserve it 💙
skincare|motivational|Small routine, big glow. Show up for your skin 🌟
skincare|romantic|Glow for me tonight. Skincare time 😘
skincare|savage|Future you will either thank you or blame you. Do skincare 🙄
study|caring|Take a deep breath and start with one small page 💙
study|romantic|I believe in you. Open the book, my brilliant love 💕
study|savage|Exams don't care about your excuses. Study 😈
teeth|caring|A healthy smile starts with a gentle brush. Do it for you 💙
teeth|motivational|Two minutes now, a confident smile for life 🏆
teeth|romantic|Brush those teeth, I want that smile always 😘
teeth|savage|Garlic and onion called. They want you to brush 🙄
wake|caring|Good morning. Stretch slowly and drink some water before you rush 💙
wake|savage|You said five more minutes an hour ago. Up 🙄
walk|caring|Fresh air is free medicine. Go for a little walk 💙
walk|savage|Your steps counter is crying. Please walk 😈
general|funny|Dei! {title} neram aachu. Ippove pannu, apparam sollu 😂
general|funny|{title}! Illana naan ippadiye 100 thadava sollitu irupen 🤣
general|funny|Reminder #∞: {title}. I'm not nagging, I'm caring 😅
general|cute|It's {title} time! Little reminder from me to you 🥰
general|cute|Hi hi! Don't forget: {title} 🌸
general|romantic|Don't forget {title}, my love. Taking care of you is my favourite thing 💘
general|romantic|{title} time. I'm always thinking of you 💕
general|savage|{title}. You said you'd remember. Prove it 😈
general|savage|Still haven't done {title}? Bold strategy 🙄
general|caring|A gentle reminder about {title}. Take care of yourself 🤗
general|caring|It's time for {title}. You've got this, and I've got you 💙
general|motivational|{title} now. Small actions build big days 💪
general|motivational|Discipline is remembering what you want. {title} 🏆
"""
}
