package com.arina.assistant.ai

import com.arina.assistant.device.ArinaNotificationListener
import com.arina.assistant.device.DeviceActions
import org.json.JSONArray
import org.json.JSONObject

/** Things only the app engine can do (screen cards, background jobs). Each returns a short result for Gemini. */
interface ToolHooks {
    fun research(question: String): String
    fun deepResearch(topic: String): String
    fun runWorkflow(goal: String): String
    fun lookCamera(question: String): String
    fun makePlan(topic: String, details: String): String = "ERROR: not available."
    fun openWindow(kind: String): String = "ERROR: not available."
    fun closeWindow(): String = "ERROR: not available."
    fun cameraControl(action: String, value: String): String = "ERROR: not available."
    fun cameraEffect(target: String, style: String, color: String, intensity: Double): String = "ERROR: not available."
    fun cameraStatus(): String = "ERROR: not available."
    fun showInterface(title: String, brief: String, style: String): String = "ERROR: not available."
    fun changeInterface(change: String): String = "ERROR: not available."
    fun listScreens(): String = "ERROR: not available."
    fun talkToAgent(name: String): String = "ERROR: not available."
    fun endPrivateChat(): String = "ERROR: not available."
    fun openScreen(name: String): String = "ERROR: not available."
    fun askAgent(agent: String, task: String): String = "ERROR: not available."
    fun listAgents(): String = "ERROR: not available."
    fun addAgent(name: String, description: String, voice: String): String = "ERROR: not available."
    fun removeAgent(name: String): String = "ERROR: not available."
    fun silenceAgents(): String = "ERROR: not available."
    fun callAgents(topic: String): String = "ERROR: not available."
    fun holdMeeting(topic: String, layout: String, theme: String, rounds: Int, members: String): String = "ERROR: not available."
    fun meetingNote(text: String): String = "ERROR: not available."
    fun takeVote(question: String, members: String): String = "ERROR: not available."
    fun endMeeting(): String = "ERROR: not available."
    fun useSkill(name: String, task: String): String
    fun saveSkill(name: String, whenText: String, steps: String): String
    fun listSkills(): String
    fun showImage(query: String): String
    fun generateImage(prompt: String, changeLast: Boolean): String
    fun stopListening(): String
    fun generateMusic(prompt: String): String
    fun diagram(title: String, outline: String, mode: String, remove: String): String
    fun showGallery(album: String, count: Int): String
    fun showFile(name: String): String
    fun showLink(url: String): String
    fun operatePhone(goal: String, chat: Boolean): String
    fun termux(command: String): String
    fun addTask(text: String): String
    fun completeTask(text: String): String
    fun listTasks(): String
    fun addRoutine(title: String, time: String, days: String, note: String): String
    fun listRoutines(): String
    fun removeRoutine(title: String): String
    fun scanPhone(): String
    fun taskStatus(): String
    fun adjustTask(note: String): String
    fun phoneBusy(): Boolean
    fun stopTasks(): String
    fun youtubeUpload(video: String, title: String, description: String, tags: String, privacy: String): String
}

/** Describes the phone tools to Gemini and runs them when Gemini asks. */
class ToolRunner(
    private val device: DeviceActions,
    private val memory: Memory,
    private val onMemoryChanged: () -> Unit,
    private val hooks: ToolHooks,
    /** The user's MCP servers; their tools are offered to Gemini beside the built-in ones. */
    val mcp: McpHub? = null
) {

    private fun decl(
        name: String,
        description: String,
        props: List<Triple<String, String, String>> = emptyList(), // name, TYPE, description
        required: List<String> = props.map { it.first }
    ): JSONObject {
        val d = JSONObject().put("name", name).put("description", description)
        if (props.isNotEmpty()) {
            val p = JSONObject()
            props.forEach { (n, t, desc) ->
                p.put(n, JSONObject().put("type", t).put("description", desc))
            }
            d.put(
                "parameters",
                JSONObject().put("type", "OBJECT").put("properties", p).put("required", JSONArray(required))
            )
        }
        return d
    }

    fun declarations(): JSONArray = JSONArray().apply {
        mcp?.declarations()?.let { for (i in 0 until it.length()) put(it.get(i)) }
        if (com.arina.assistant.BuildConfig.ENTRIX) {
            put(decl("make_plan", "Build a written plan or step-by-step guideline on any subject and show it in a window on screen. Use when the user says make a plan, a guideline, a roadmap, a study plan, a schedule for something. After it returns, say the headline of the plan in one or two sentences.", listOf(
                Triple("topic", "STRING", "The subject of the plan, in the user's own words."),
                Triple("details", "STRING", "Any extra wishes: time available, level, goal. Empty if none."))))
            put(decl("open_window", "Open a window on screen. kind is 'camera' to open the camera studio (clean live camera, no phone camera app), 'plan' to show the last plan again, or 'gestures' to show the list of hand signs and what each does.", listOf(Triple("kind", "STRING", "camera, plan or gestures"))))
            put(decl("close_window", "Close the window that is open on screen."))
            put(decl("camera_control", "Control the clean camera studio (open it first with open_window kind camera). Do exactly what he asks, nothing extra. Actions: 'switch' (swap front and back camera), 'front', 'back', 'zoom' (value is a number like 2, or 'in' or 'out'), 'torch' (value on or off, back camera only), 'flip' (mirror the picture left-right), 'photo' (take a picture, saved to the gallery with effects on it), 'clear' (remove all effects, or only those on the target named in value: eyes, face, hand, screen).", listOf(
                Triple("action", "STRING", "switch, front, back, zoom, torch, flip, photo or clear."),
                Triple("value", "STRING", "Only for zoom, torch and clear. Empty otherwise."))))
            put(decl("camera_effect", "Add a coloured 2D/3D effect in the camera studio, drawn live on what the camera tracks. It takes a few seconds to build (a building indicator shows), so say first, in one short line, that you are building it. For a hand effect first ask him to hold his hand open facing the camera as if holding a glass, wait for his answer, then call this. Targets and styles: eyes = tomoe (three red comma marks around the pupil), ring, slit, star, spiral, glow, ripple (water rings), heart; hand or right_hand or left_hand = spiral (spinning energy orb), plasma, fire, ice, lightning, galaxy (tiny spinning stars); face = aura, halo, sparkles; screen = tint, sparkles, rain, snow. These are GENERIC looks I draw myself: when he names a character or anime effect, pick the nearest style and tell him plainly it is a similar look, not an exact copy.", listOf(
                Triple("target", "STRING", "eyes, face, hand, right_hand, left_hand or screen."),
                Triple("style", "STRING", "One style from the list for that target."),
                Triple("color", "STRING", "A colour word in English such as red, blue, green, purple, gold, rainbow. Empty for the style's own colour."),
                Triple("intensity", "NUMBER", "0.5 subtle, 1 normal, 1.5 strong."))))
            put(decl("camera_status", "Tell what the camera studio is tracking this very second: faces seen, hands seen, which camera, zoom, effects on screen. Call it when he asks whether you can see his face or hand, instead of guessing."))
            put(decl("ask_agent", "Hand a task to one of your helper agents, chosen by what each one is good at (see the team list in your instructions or call list_agents). The agent works with its own brain and may speak its answer aloud in its own voice. Use it for a second opinion or to split a bigger job; you may call several agents one after another. Then tell the user in one short line what the agent found; do not repeat everything.", listOf(
                Triple("agent", "STRING", "The agent's nickname (or its number in the list)."),
                Triple("task", "STRING", "What the agent should do, in full, in the user's language."))))
            put(decl("call_agents", "Call all the helper agents together as a team. Use it when the user says to call, summon or gather the agents or the team, or wants to talk with all of them (for example in Bengali: এজেন্টদের ডাকো, সবাইকে ডাকো). They come one after another, each in its own voice, introduce themselves and ask the user one question each about the topic. After calling this, stay quiet until the result says they finished, then listen to the user's answers.", listOf(
                Triple("topic", "STRING", "What the team should talk with the user about, or empty for a general hello."))))
            put(decl("hold_meeting", "Hold a live group-call meeting where the three helper agents talk with each other and with Sir, one at a time, each in its own voice, on a screen you choose. Use it when Sir wants a discussion, a meeting, a council, a debate, brainstorming or a group call with the agents. Pick a layout and a theme that fit the mood: layout 'call' (video-call tiles), 'chat' (messenger bubbles) or 'table' (round table); theme 'blue', 'neon', 'amber' or 'violet'. After calling it say NOTHING; the agents take over. While it runs, if Sir speaks, pass his words to meeting_note and stay quiet otherwise. Do not start any other task during the meeting.", listOf(
                Triple("topic", "STRING", "What the meeting is about."),
                Triple("layout", "STRING", "call, chat or table."),
                Triple("theme", "STRING", "blue, neon, amber or violet."),
                Triple("rounds", "STRING", "How many rounds of talking, 1 to 3. Default 2."),
                Triple("members", "STRING", "Optional: only these agents, nicknames separated by commas. Empty = the whole team."))))
            put(decl("list_agents", "List the helper agents with their nicknames and descriptions."))
            put(decl("add_agent", "Add a new helper agent to the team when Sir asks. Give it a nickname and a description of who it is: its job, expertise and personality.", listOf(
                Triple("name", "STRING", "The nickname Sir will call it by."),
                Triple("description", "STRING", "Who it is: job, expertise, personality, how it talks."),
                Triple("voice", "STRING", "Optional Gemini voice name, for example Puck, Kore, Charon, Aoede, Fenrir, Leda, Orus, Zephyr. Empty = pick one."))))
            put(decl("remove_agent", "Remove a helper agent from the team when Sir asks.", listOf(Triple("name", "STRING", "The agent's nickname."))))
            put(decl("take_vote", "Ask the helper agents to vote on a question, one after another, each in its own voice with a one-sentence reason; the result is counted and shown. Use it when Sir wants the team to decide between options or to say yes or no. After calling it, say nothing.", listOf(
                Triple("question", "STRING", "The question or the options to vote on."),
                Triple("members", "STRING", "Optional: only these agents, nicknames separated by commas. Empty = the whole team."))))
            put(decl("meeting_note", "While a meeting runs: give the agents what Sir just said, word for word, so they answer it in their next turns.", listOf(Triple("text", "STRING", "What Sir said."))))
            put(decl("end_meeting", "End the running meeting now."))
            put(decl("silence_agents", "Make all helper agents stop talking right now."))
            put(decl("show_interface", "Open a custom screen for Sir, like a JARVIS holographic display. You do NOT write code: a designer builds it from your brief in a few seconds, and you keep talking meanwhile. Use it for almost any answer that benefits from being seen: results, plans, comparisons, dashboards, charts, timers, schedules, checklists, trip or study boards, status of a job, a clock or countdown, a form, a calculator, a game board. Put every fact and number to show inside the brief, since the designer knows nothing else. The screen can have buttons that ask you something when tapped.", listOf(
                Triple("title", "STRING", "Short title of the screen."),
                Triple("brief", "STRING", "What the screen must show and how it should feel: all the content and data, the layout idea, and the mood. Full detail, in the user's language."),
                Triple("style", "STRING", "Optional look: blue glass, neon, amber, violet, minimal, hologram, terminal. Empty = you choose what fits."))))
            put(decl("talk_to_agent", "Start a private one-to-one conversation between Sir and one helper agent, when he says he wants to talk to that agent alone. You go quiet; the agent hears him directly and answers in its own voice on a chat screen. Say nothing after calling it.", listOf(Triple("name", "STRING", "The agent's nickname."))))
            put(decl("end_private_chat", "End the private conversation with an agent when Sir is done or asks for you back."))
            put(decl("list_screens", "List the screens you designed earlier (plans, dashboards, meetings...) that are saved on the phone, newest first."))
            put(decl("open_screen", "Open a saved screen again when Sir asks to see something from before (for example yesterday's plan). Empty name = the newest one. After opening you can change it with change_interface.", listOf(Triple("name", "STRING", "Words from the screen's title."))))
            put(decl("change_interface", "Change the screen that is open now, as Sir asks: different colours, layout, more or less detail, add a chart or a button, rename, translate, anything. The designer edits the current screen and keeps what Sir did not ask to change.", listOf(
                Triple("change", "STRING", "Exactly what to change, in detail."))))
        }
        put(decl("open_app", "Open an installed app.", listOf(Triple("app_name", "STRING", "App name in English as shown on the phone, e.g. WhatsApp, YouTube, Camera, Chrome."))))
        put(decl("call_contact", "Call a saved contact or a phone number.", listOf(Triple("name_or_number", "STRING", "Contact name as spoken, or digits of a phone number."))))
        put(decl("send_sms", "Send an SMS text message.", listOf(
            Triple("recipient", "STRING", "Contact name or phone number."),
            Triple("message", "STRING", "The text to send.")
        )))
        put(decl("set_volume", "Set the media volume.", listOf(Triple("percent", "INTEGER", "0 to 100."))))
        put(decl("toggle_flashlight", "Turn the flashlight on or off.", listOf(Triple("on", "BOOLEAN", "true for on, false for off."))))
        put(decl("press_button", "Press a system button (needs Device Control enabled).", listOf(Triple("button", "STRING", "One of: home, back, recents, notifications, quick_settings, screenshot, lock_screen."))))
        put(decl("tap_text", "Tap an on-screen item that shows the given text (needs Device Control enabled).", listOf(Triple("text", "STRING", "Visible text of the button or item."))))
        put(decl("open_settings", "Open a phone settings screen. Cannot flip switches itself.", listOf(Triple("section", "STRING", "One of: wifi, bluetooth, display, sound, battery, airplane, location, apps, mobile_data, accessibility, main."))))
        put(decl("research", "Look something up on the web in the background and announce the answer when ready. Use for news, prices, scores, who holds a role, current facts, comparisons or anything you are not sure about or that can change; never answer those from memory. Returns at once; the answer is spoken later.", listOf(Triple("question", "STRING", "The full question to research, in English or the user's language."))))
        put(decl("remember", "Save one important fact about the user to long-term memory.", listOf(Triple("fact", "STRING", "One short English sentence, e.g. 'The user prefers short answers.'"))))
        put(decl("forget", "Delete remembered facts that contain this text.", listOf(Triple("text", "STRING", "Word or phrase that identifies the fact to delete."))))
        put(decl("web_search", "Open a web search in the browser so the user can see the results himself.", listOf(Triple("query", "STRING", "Search query."))))
        put(decl("open_url", "Open a web address in the browser.", listOf(Triple("url", "STRING", "Website address."))))
        put(decl("set_alarm", "Set an alarm.", listOf(
            Triple("hour", "INTEGER", "Hour in 24-hour time, 0-23."),
            Triple("minute", "INTEGER", "Minute 0-59."),
            Triple("label", "STRING", "Optional alarm name.")
        ), required = listOf("hour", "minute")))
        put(decl("read_notifications", "Read the latest notifications on the phone (needs Notification access)."))
        put(decl("task_status", "What Entrion is doing in the background RIGHT NOW (phone task, research, workflow): the goal, the latest step and how long it has run. Call it whenever the user asks 'what are you doing', 'how far', 'is it done' while a task runs. You can talk and answer other questions while tasks run; this lets you answer honestly."))
        put(decl("adjust_task", "Change a phone task that is ALREADY running, without stopping it: use it when the user says something about the running task ('not that one', 'send this instead', 'also do...', 'use the other app'). Pass his words clearly in the note. The task follows it at its next step.", listOf(Triple("note", "STRING", "What the user wants changed, in plain words, with every detail he gave.")), required = listOf("note")))
        put(decl("stop_tasks", "Stop everything running in the background (phone task and research) when the user says stop, cancel or leave it."))
        put(decl("get_status", "Get the current date, time and battery level."))
        put(decl("deep_research", "Start a long, thorough research job in the background (many web searches over a few minutes, then a full written report on screen and a spoken summary). Use for big questions, comparisons, 'research X for me', study-style tasks. Returns at once.", listOf(Triple("topic", "STRING", "The full topic or question to research, with any details the user gave."))))
        put(decl("run_workflow", "Do a big multi-part TEXT job on its own (it only searches, analyses, writes text and code; it cannot make videos, images or files, and cannot touch apps; for those use operate_phone): it plans the steps, runs independent steps in parallel in the background (web look-ups, analysis, writing, coding, debugging), then shows the finished result on screen. Use for 'build / write / fix / compare / prepare X' jobs that would take a person an hour or more. Returns at once.", listOf(Triple("goal", "STRING", "The complete goal with every detail the user gave."))))
        put(decl("look_camera", "Take one photo with the FRONT camera (it faces the user) and look at it. Use when the user asks you to look at him or what is in front of the phone: how he looks, whether he seems tired, what he is holding, to read something shown to the camera. Returns a description.", listOf(Triple("question", "STRING", "What to find out from the photo, in English."))))
        put(decl("use_skill", "Do the user's task by following a saved skill's step-by-step rules exactly, carefully and checked at the end. Runs in the background and shows the finished result on screen. Returns at once.", listOf(Triple("name", "STRING", "Skill name."), Triple("task", "STRING", "The complete task with every detail the user gave."))))
        put(decl("save_skill", "Save a new skill: a name and the step-by-step instructions for doing that kind of work, so it can be reused.", listOf(Triple("name", "STRING", "Short skill name."), Triple("when", "STRING", "One line: when this skill applies."), Triple("steps", "STRING", "Numbered step-by-step instructions."))))
        put(decl("list_skills", "List the saved skills."))
        put(decl("show_image", "Find pictures on the web and show them on screen for one minute. Use when the user asks to see a photo or picture of someone or something.", listOf(Triple("query", "STRING", "Web image search query in English, e.g. 'Lionel Messi photo'."))))
        put(decl("play_song", "Play a song or video in YouTube in ONE step: it searches, taps the first real result and checks that it is really playing. Use this for 'play X', 'গান চালাও'. Result says CONFIRMED only when proven playing.", listOf(Triple("query", "STRING", "Song and artist, e.g. 'Sunflower Post Malone'."))))
        put(decl("stop_listening", "Switch yourself off (stop listening) after a short goodbye. Use when he says stop, bye, sleep, or agrees to switch off while the phone charges."))
        put(decl("generate_image", "MAKE a brand-new picture from a description (art, logo idea, poster, scene), or change the last picture you made. It is saved to his gallery and shown on screen. Not for finding existing photos of real people or things: use show_image for that. Write 'prompt' in English, rich and specific. Set change_last true to edit the previous picture (e.g. 'make it darker').", listOf(
            Triple("prompt", "STRING", "What to draw, in detail, in English."),
            Triple("change_last", "BOOLEAN", "true to modify the last generated picture instead of making a new one.")
        ), required = listOf("prompt")))
        put(decl("generate_music", "MAKE a brand-new song or instrumental piece from a description (style, mood, instruments, language, lyrics idea). It takes up to a minute, so tell him it is being made. The finished song is saved on his phone (Music/Entrion) and is in the sidebar, Generate Studio. Not for playing an existing song: use play_song for that. Write 'prompt' in English, specific: genre, mood, tempo, instruments, voice type, and the topic or lyrics.", listOf(
            Triple("prompt", "STRING", "What the song should be, in detail, in English.")
        ), required = listOf("prompt")))
        put(decl("diagram", "Make or change a mind-map / flowchart the user can also edit by hand on screen. 'outline': one box per line, two spaces of indent = child of the line above; 'A -> B -> C' draws arrows. mode 'new' replaces the diagram, 'add' adds boxes to the one on screen (existing boxes keep their place). 'remove' lists box names to delete, separated by commas. With an empty outline it just opens the current diagram.", listOf(
            Triple("title", "STRING", "Short title (new diagrams only)."),
            Triple("outline", "STRING", "The boxes and links."),
            Triple("mode", "STRING", "new or add"),
            Triple("remove", "STRING", "Box names to delete, comma separated.")
        ), required = listOf("outline")))
        put(decl("show_gallery", "Show the user's own recent photos from the phone gallery on screen for one minute.", listOf(
            Triple("album", "STRING", "Album/folder name such as Camera, Screenshots, WhatsApp; empty for all photos."),
            Triple("count", "INTEGER", "How many newest photos, 1 to 8.")
        ), required = listOf("count")))
        put(decl("show_file", "Find a file on the phone by (part of) its name and show it on screen: images, PDFs and text files can be previewed.", listOf(Triple("name", "STRING", "Part of the file name."))))
        put(decl("show_link", "Show a web page on screen inside a card for one minute.", listOf(Triple("url", "STRING", "Website address."))))
        put(decl("operate_phone", "Operate the phone by itself like a person: open apps, search, tap, type, scroll, e.g. play a video on YouTube, or have a text conversation with another AI app (ChatGPT, Gemini, Claude...) and bring back a plan or answer. Runs in the background after the user allows it. Needs Device control enabled.", listOf(
            Triple("goal", "STRING", "The complete goal in English with every detail, e.g. 'Open YouTube, search for Arijit Singh songs and play the first video' or 'Open ChatGPT and discuss YouTube automation with it, then write a plan'."),
            Triple("chat", "BOOLEAN", "true only when the job is a back-and-forth text conversation with another AI app; otherwise false.")
        ), required = listOf("goal")))
        put(decl("add_task", "Add an item to the user's to-do list shown on the home screen.", listOf(Triple("text", "STRING", "The task, short, in the user's words (English or Bengali)."))))
        put(decl("complete_task", "Mark a to-do item as done.", listOf(Triple("text", "STRING", "Part of the task text."))))
        put(decl("list_tasks", "Read the user's open to-do items."))
        put(decl("add_routine", "Add a routine: Entrion reminds the user (notification and voice) at this time on these days.", listOf(
            Triple("title", "STRING", "What the routine is, e.g. 'Study', 'Gym', 'Sleep'."),
            Triple("time", "STRING", "24-hour time like 21:30."),
            Triple("days", "STRING", "'daily', 'weekdays', 'weekend', or day names like 'mon,wed,fri'. Empty means daily."),
            Triple("note", "STRING", "Optional extra detail to say, e.g. 'Read 30 pages'.")
        ), required = listOf("title", "time")))
        put(decl("list_routines", "Read the user's routines."))
        put(decl("remove_routine", "Delete a routine.", listOf(Triple("title", "STRING", "Part of the routine's title."))))
        put(decl("send_message", "Send a WhatsApp message to a person BY NAME or number in one step. It opens the chat, checks it is the right person, types the text, presses Send and checks the message really appeared. Use this instead of operate_phone for any WhatsApp message. The result says CONFIRMED only when proven. Never call it twice for the same message. Write 'text' as the message the user wants sent, in first person and in his language and script, polished the way he would say it on his best day (see WRITING FOR HIM), same meaning, nothing added; use his words verbatim only if he said exactly this.", listOf(
            Triple("to", "STRING", "Contact name as the user said it, or a full phone number."),
            Triple("text", "STRING", "The message to send."),
            Triple("send", "BOOLEAN", "true to send now. false only if he asked just to prepare or draft it."),
            Triple("app", "STRING", "Empty or 'whatsapp' = WhatsApp (verified one-step send). 'messenger', 'telegram', 'instagram', 'signal', 'imo' or another chat app = the phone agent opens that app, finds the person, types and sends (slower, checked at the end). For a plain text message use send_sms instead.")
        ), required = listOf("to", "text")))
        put(decl("app_action", "Do something in an app WITHOUT touching the screen, using the app's own shortcut. Faster and more reliable than operate_phone for these. Tell the user honestly what the result says (for email and WhatsApp the draft is ready but they press Send).", listOf(
            Triple("action", "STRING", "email (a=to address, b=subject, c=text) | whatsapp (a=phone number with country code, b=message) | maps (a=place) | youtube_search (a=query) | web_search (a=query) | share (a=text) | timer (a=seconds, b=label) | calendar_event (a=title, b=notes)."),
            Triple("a", "STRING", "First value, see action."), Triple("b", "STRING", "Second value, see action."), Triple("c", "STRING", "Third value, see action.")
        ), required = listOf("action")))
        put(decl("look_screen", "Read what is on the phone's screen right now (all visible text and buttons). Use when the user asks what is on the screen, or to check the result of something. You CAN read the screen; never say you cannot."))
        put(decl("phone_control", "Change a phone setting directly and read the real result back. Prefer this over operate_phone for these. Say what you did only from the returned result; if it starts with ERROR, say so and follow the hint.", listOf(
            Triple("action", "STRING", "One of: brightness, volume_media, volume_ring, volume_alarm, volume_call, ringer, dnd, rotation, media, answer_call, end_call, speaker, wifi, bluetooth, hotspot, airplane, location, mobile_data."),
            Triple("value", "STRING", "brightness/volume: 0-100. ringer: normal|vibrate|silent. dnd, rotation, speaker, wifi, bluetooth, hotspot, airplane, location, mobile_data: on|off. media: play|pause|next|previous|stop. Empty for answer_call/end_call.")
        ), required = listOf("action")))
        put(decl("youtube_upload", "Upload a video file from the phone to the user's OWN YouTube channel directly (needs YouTube connected in Connectors). Much faster and more reliable than operating the YouTube app. Runs in the background; the result is announced when finished. Returns at once.", listOf(
            Triple("video", "STRING", "Part of the video file name on the phone (Downloads, Movies, DCIM...)."),
            Triple("title", "STRING", "Video title."),
            Triple("description", "STRING", "Video description, may include hashtags."),
            Triple("tags", "STRING", "Comma-separated tags."),
            Triple("privacy", "STRING", "public, unlisted or private. Use private unless the user clearly said public.")
        ), required = listOf("video", "title")))
        put(decl("save_web_images", "Find pictures of something on the web and SAVE them into the phone's gallery (Pictures/Entrion/<topic>), e.g. 'save 5 photos of Cox's Bazar'. Runs in one step; the result says how many were really saved. Use it when he wants photos downloaded or collected, also as the first step of making a video from them.", listOf(
            Triple("query", "STRING", "What the pictures should show."),
            Triple("count", "INTEGER", "How many to save, 1 to 8. Default 5.")
        ), required = listOf("query")))
        put(decl("make_video", "Make a short silent slideshow video (vertical, a few seconds per picture) from pictures already saved by save_web_images or generate_image, and save it in the gallery (Movies/Entrion). Takes a little while. Result says CONFIRMED only when the file is saved. No sound or effects yet; say so if he wants music.", listOf(
            Triple("topic", "STRING", "Part of the picture folder name (the topic used when saving). Empty = the newest pictures."),
            Triple("seconds_each", "INTEGER", "Seconds each picture stays, 1 to 8. Default 3.")
        )))
        put(decl("scan_phone", "Check the installed apps for suspicious ones (heuristic, not an antivirus). Results are listed in Settings, Phone Health."))
        put(decl("termux", "Run one shell command in Termux. The user is asked to allow every command before it runs. Returns the output.", listOf(Triple("command", "STRING", "The bash command line."))))
    }

    fun run(name: String, args: JSONObject): String {
        Diag.log("tool $name ${args.toString().take(120)}")
        val t0 = System.currentTimeMillis()
        val out = runTool(name, args)
        Diag.log("  -> ${out.take(160)}")
        Diag.log("metric tool=$name ms=${System.currentTimeMillis() - t0} ok=${!out.startsWith("ERROR") && !out.startsWith("NOT CONFIRMED")}")
        return out
    }

    private fun runTool(name: String, args: JSONObject): String = try {
        when {
            // The phone task is using the screen: touching it from here would wreck its work.
            name in SCREEN_TOOLS && hooks.phoneBusy() -> "BUSY: the phone task is using the screen right now. Do not tap, open or press anything yourself. Use task_status to see its progress and wait for its result."
            mcp != null && mcp.owns(name) -> mcp.call(name, args)
            else -> runBuiltin(name, args)
        }
    } catch (e: Exception) { "ERROR: ${e.message}" }

    private val messenger by lazy { MessageSender(device) }
    private val song by lazy { SongPlayer(device.context, device) }
    private val SCREEN_TOOLS = setOf("play_song", "send_message", "tap_text", "press_button", "open_app", "open_url", "app_action", "phone_control", "open_settings")

    /** After opening something, look at the screen once: if a pop-up, banner or chooser is in the way, say so, so the agent can offer to deal with it. */
    private fun popupNote(result: String): String {
        if (!result.startsWith("OK")) return ""
        return try {
            Thread.sleep(1600)
            val snap = com.arina.assistant.device.ArinaAccessibilityService.instance?.snapshot(textMax = 60, maxNodes = 80) ?: return ""
            val t = snap.text
            val found = listOf("Cancel", "Not now", "No thanks", "Skip", "Close", "Dismiss", "Allow", "Accept", "Agree", "Open in app", "Use the app", "Sign in", "Continue with Google", "Just once", "Always", "Later", "OK")
                .filter { Regex("(^|[\\s\"'|\\[(])" + Regex.escape(it) + "($|[\\s\"'|\\])!.])", RegexOption.IGNORE_CASE).containsMatchIn(t) }
            if (found.isEmpty()) "" else " | SCREEN NOTE: in ${snap.app} something may be in the way (buttons seen: ${found.joinToString(", ")}). Tell him in one natural line what you see and ask if he wants you to tap it away; do not tap anything yourself unless he agrees."
        } catch (e: Exception) { "" }
    }

    private fun runBuiltin(name: String, args: JSONObject): String = try {
        when (name) {
            "open_app" -> device.openApp(args.optString("app_name")).let { it + popupNote(it) }
            "call_contact" -> device.call(args.optString("name_or_number"))
            "send_sms" -> device.sendSms(args.optString("recipient"), args.optString("message"))
            "set_volume" -> device.setVolume(args.optInt("percent", 50))
            "toggle_flashlight" -> device.flashlight(args.optBoolean("on", true))
            "press_button" -> device.pressButton(args.optString("button"))
            "send_message" -> if (args.optString("app").trim().lowercase().let { it.isNotEmpty() && it != "whatsapp" && it != "wa" })
                hooks.operatePhone("Open the ${args.optString("app").trim()} app. Find the chat with \"${args.optString("to").trim()}\" (use the search box if needed; make sure it is exactly that person). Tap the message box, type exactly this text and nothing else: ${args.optString("text").trim()} . Then tap Send ${if (args.optBoolean("send", true)) "" else "NOT: only leave the text typed in the box and stop "}and finish ONLY when the sent message appears in the conversation; give that message text as your evidence.", false)
            else messenger.send(args.optString("to"), args.optString("text"), args.optBoolean("send", true))
            "app_action" -> device.appAction(args.optString("action"), args.optString("a"), args.optString("b"), args.optString("c"))
            "look_screen" -> {
                val svc = com.arina.assistant.device.ArinaAccessibilityService.instance
                val snap = svc?.snapshot(textMax = 200, maxNodes = 120)
                if (svc == null) "ERROR: Device Control is off. Ask the user to turn it on in Permissions."
                else if (snap == null) "ERROR: the screen could not be read right now."
                else "SCREEN of ${snap.app}:\n${snap.text}"
            }
            "phone_control" -> device.control(args.optString("action"), args.optString("value"))
            "tap_text" -> device.tapText(args.optString("text"))
            "open_settings" -> device.openSettings(args.optString("section", "main"))
            "research" -> hooks.research(args.optString("question"))
            "deep_research" -> hooks.deepResearch(args.optString("topic"))
            "run_workflow" -> hooks.runWorkflow(args.optString("goal"))
            "look_camera" -> hooks.lookCamera(args.optString("question"))
            "make_plan" -> hooks.makePlan(args.optString("topic"), args.optString("details"))
            "open_window" -> hooks.openWindow(args.optString("kind"))
            "close_window" -> hooks.closeWindow()
            "camera_control" -> hooks.cameraControl(args.optString("action"), args.optString("value"))
            "camera_effect" -> hooks.cameraEffect(args.optString("target"), args.optString("style"), args.optString("color"), args.optDouble("intensity", 1.0))
            "camera_status" -> hooks.cameraStatus()
            "ask_agent" -> hooks.askAgent(args.optString("agent"), args.optString("task"))
            "list_agents" -> hooks.listAgents()
            "add_agent" -> hooks.addAgent(args.optString("name"), args.optString("description"), args.optString("voice"))
            "remove_agent" -> hooks.removeAgent(args.optString("name"))
            "call_agents" -> hooks.callAgents(args.optString("topic"))
            "hold_meeting" -> hooks.holdMeeting(args.optString("topic"), args.optString("layout"), args.optString("theme"), args.optString("rounds").trim().toIntOrNull() ?: 2, args.optString("members"))
            "meeting_note" -> hooks.meetingNote(args.optString("text"))
            "take_vote" -> hooks.takeVote(args.optString("question"), args.optString("members"))
            "end_meeting" -> hooks.endMeeting()
            "silence_agents" -> hooks.silenceAgents()
            "show_interface" -> hooks.showInterface(args.optString("title"), args.optString("brief"), args.optString("style"))
            "change_interface" -> hooks.changeInterface(args.optString("change"))
            "list_screens" -> hooks.listScreens()
            "talk_to_agent" -> hooks.talkToAgent(args.optString("name"))
            "end_private_chat" -> hooks.endPrivateChat()
            "open_screen" -> hooks.openScreen(args.optString("name"))
            "use_skill" -> hooks.useSkill(args.optString("name"), args.optString("task"))
            "save_skill" -> hooks.saveSkill(args.optString("name"), args.optString("when"), args.optString("steps"))
            "list_skills" -> hooks.listSkills()
            "show_image" -> hooks.showImage(args.optString("query"))
            "play_song" -> song.play(args.optString("query"))
            "save_web_images" -> WebImages.save(device.context, args.optString("query"), args.optInt("count", 5))
            "make_video" -> VideoMaker.make(device.context, args.optString("topic"), args.optInt("seconds_each", 3))
            "stop_listening" -> hooks.stopListening()
            "generate_music" -> hooks.generateMusic(args.optString("prompt"))
            "generate_image" -> hooks.generateImage(args.optString("prompt"), args.optBoolean("change_last", false))
            "diagram" -> hooks.diagram(args.optString("title"), args.optString("outline"), args.optString("mode", "new"), args.optString("remove"))
            "show_gallery" -> hooks.showGallery(args.optString("album"), args.optInt("count", 4))
            "show_file" -> hooks.showFile(args.optString("name"))
            "show_link" -> hooks.showLink(args.optString("url"))
            "operate_phone" -> hooks.operatePhone(args.optString("goal"), args.optBoolean("chat", false))
            "termux" -> hooks.termux(args.optString("command"))
            "add_routine" -> hooks.addRoutine(args.optString("title"), args.optString("time"), args.optString("days"), args.optString("note"))
            "list_routines" -> hooks.listRoutines()
            "remove_routine" -> hooks.removeRoutine(args.optString("title"))
            "scan_phone" -> hooks.scanPhone()
            "youtube_upload" -> hooks.youtubeUpload(args.optString("video"), args.optString("title"), args.optString("description"), args.optString("tags"), args.optString("privacy", "private"))
            "add_task" -> hooks.addTask(args.optString("text"))
            "complete_task" -> hooks.completeTask(args.optString("text"))
            "list_tasks" -> hooks.listTasks()
            "remember" -> {   // result text is for the model only: it must not be spoken
                val added = memory.add(args.optString("fact"))
                onMemoryChanged()
                if (added) "OK: saved quietly. Say NOTHING about it; carry on with what he was doing." else "OK: already known. Say nothing about it."
            }
            "forget" -> {
                val n = memory.forget(args.optString("text"))
                onMemoryChanged()
                if (n > 0) "OK: forgot $n item(s)." else "ERROR: nothing matched."
            }
            "web_search" -> device.webSearch(args.optString("query"))
            "open_url" -> device.openUrl(args.optString("url")).let { it + popupNote(it) }
            "set_alarm" -> device.setAlarm(args.optInt("hour"), args.optInt("minute"), args.optString("label", "Entrion"))
            "read_notifications" -> ArinaNotificationListener.instance?.summary()
                ?: "ERROR: Notification access is off. Ask the user to turn it on in the Settings tab."
            "get_status" -> device.status()
            "task_status" -> hooks.taskStatus()
            "stop_tasks" -> hooks.stopTasks()
            "adjust_task" -> hooks.adjustTask(args.optString("note"))
            else -> "ERROR: unknown tool $name"
        }
    } catch (e: Exception) {
        "ERROR: ${e.message}"
    }
}
