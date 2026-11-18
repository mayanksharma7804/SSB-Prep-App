// Builds app/src/main/assets/content/learn.json from converted legacy content + new content.
// Usage: node build_learn.js <legacy_content.json> <out learn.json>
const fs = require("fs");
const [, , inFile, outFile] = process.argv;
const L = JSON.parse(fs.readFileSync(inFile, "utf8"));

const bulletsFrom = (s) =>
  (s || "")
    .split(/\n|•/)
    .map((x) => x.replace(/^[\s\-–]+/, "").trim())
    .filter(Boolean);

const slug = (s) => s.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/(^-|-$)/g, "").slice(0, 48);

// "Description" strings from setupTask() → text + bullets.
function taskTopic(t, extra = {}) {
  const lines = t.description.split("\n").map((l) => l.trim());
  const paras = [];
  const bullets = [];
  for (const l of lines) {
    if (!l) continue;
    if (/^(•|\d+\.|-)/.test(l)) bullets.push(l.replace(/^(•|-)\s*/, ""));
    else paras.push(l);
  }
  const blocks = [];
  if (paras.length) blocks.push({ type: "text", text: paras.join("\n\n") });
  if (bullets.length) blocks.push({ type: "bullets", bullets });
  const tips = bulletsFrom(t.tips);
  if (tips.length) blocks.push({ type: "tips", title: "Tips", bullets: tips });
  return { id: slug(t.title), title: t.title, summary: null, chapters: [{ title: null, summary: null, blocks }], ...extra };
}

// Legacy KnowledgeCategory → chapter.
const chapter = (c) => ({ title: c.title, summary: c.summary, blocks: c.blocks });

// ------------------------------------------------------------------- new content
const screening = [
  {
    id: "oir",
    title: "OIR — Officer Intelligence Rating",
    summary: "Verbal and non-verbal reasoning tests on Day 1.",
    chapters: [
      {
        title: null,
        summary: null,
        blocks: [
          { type: "text", text: "The OIR is a set of reasoning tests taken on Day 1 (Screening). There are usually two booklets — each mixing verbal and non-verbal questions — with roughly 30 minutes per booklet. Your OIR score is combined with your PPDT performance to decide whether you are screened in." },
          { type: "items", items: [
            { title: "Verbal reasoning", body: "Series (number/letter), coding–decoding, analogies, odd one out, blood relations, direction sense, ranking and order, jumbled sentences, simple mathematical reasoning." },
            { title: "Non-verbal reasoning", body: "Figure series, figure analogies, odd figure out, mirror and water images, embedded figures, figure completion, dot situations, paper folding and cutting." },
            { title: "How it's graded", body: "Scores are converted into an OIR rating band. A strong OIR helps, but it is assessed together with PPDT — a good PPDT can carry an average OIR and vice versa." },
          ] },
          { type: "tips", title: "Tips", bullets: [
            "Speed and accuracy both matter — don't get stuck on one question.",
            "Practise 20–30 mixed questions daily for a few weeks before your SSB.",
            "Revise common series patterns (squares, cubes, primes, alternating series).",
            "Read every question fully — many errors come from misreading.",
          ] },
        ],
      },
    ],
  },
  {
    id: "ppdt",
    title: "PPDT — Picture Perception & Description Test",
    summary: "Story writing, narration and group discussion on Day 1.",
    chapters: [
      {
        title: "How the test runs",
        summary: null,
        blocks: [
          { type: "bullets", bullets: [
            "A hazy picture is shown for 30 seconds.",
            "You get 1 minute to note the characters you perceive — number, age, gender and mood — and the action.",
            "You then have 4 minutes to write a story based on the picture.",
            "In your group, each candidate narrates their story (about 1 minute each).",
            "The group then discusses and tries to arrive at a common story.",
          ] },
        ],
      },
      {
        title: "Writing a good PPDT story",
        summary: null,
        blocks: [
          { type: "bullets", bullets: [
            "Base the story on what is actually in the picture — perception matters.",
            "Have a clear central character (your age group) who leads the action.",
            "Cover what led to the scene, what is happening, and a positive, practical outcome.",
            "Keep it realistic; avoid heroics or tragic endings.",
          ] },
        ],
      },
      {
        title: "Narration and group discussion",
        summary: null,
        blocks: [
          { type: "tips", title: "Tips", bullets: [
            "Narrate confidently in a steady voice, maintaining eye contact with the group.",
            "Finish your narration within the time.",
            "In the discussion, listen and build on others' points — aim for a common story.",
            "Don't shout or dominate; one well-timed logical point beats many loud ones.",
          ] },
        ],
      },
    ],
  },
];

const missiles = {
  id: "missiles",
  title: "Missile systems",
  summary: "India's strategic and tactical missiles.",
  chapters: [
    {
      title: "Integrated Guided Missile Development Programme",
      summary: "The foundation of India's missile capability.",
      blocks: [
        { type: "text", text: "The IGMDP was launched in 1983 under DRDO, led by Dr A.P.J. Abdul Kalam. It produced the Prithvi, Agni, Akash, Trishul and Nag missiles and built the industrial base for later programmes." },
      ],
    },
    {
      title: "Ballistic missiles",
      summary: "Surface-to-surface strategic and tactical missiles.",
      blocks: [
        { type: "items", items: [
          { title: "Agni series", body: "India's main family of nuclear-capable ballistic missiles, from short range (Agni-I) to intercontinental range (Agni-V). Agni-P is a newer-generation canisterised missile. Agni-V was tested with MIRV technology under Mission Divyastra in 2024." },
          { title: "Prithvi", body: "India's first indigenous ballistic missile from the IGMDP — short-range and nuclear-capable. A naval variant, Dhanush, is ship-launched." },
          { title: "Pralay", body: "A quasi-ballistic, short-range conventional surface-to-surface missile." },
          { title: "K-series (K-4, K-15)", body: "Submarine-launched ballistic missiles for India's nuclear-powered submarines (Arihant class), giving the Navy a sea-based deterrent." },
        ] },
      ],
    },
    {
      title: "Cruise missiles",
      summary: "Low-flying, precision-guided missiles.",
      blocks: [
        { type: "items", items: [
          { title: "BrahMos", body: "A supersonic cruise missile developed jointly by India (DRDO) and Russia. It can be launched from land, ships, submarines and Su-30MKI aircraft, and is among the fastest cruise missiles in service. Its name combines the Brahmaputra and Moskva rivers." },
          { title: "Nirbhay / ITCM", body: "An indigenous long-range subsonic cruise missile programme." },
        ] },
      ],
    },
    {
      title: "Air defence missiles",
      summary: "Protecting the skies.",
      blocks: [
        { type: "items", items: [
          { title: "Akash", body: "Indigenous medium-range surface-to-air missile system used by the Army and Air Force. Akash-NG is its newer version." },
          { title: "MRSAM (Barak-8)", body: "Medium-range surface-to-air missile developed with Israel; used on Navy ships and by the Air Force and Army." },
          { title: "QRSAM", body: "Quick Reaction Surface-to-Air Missile for protecting moving columns." },
          { title: "S-400 Triumf", body: "Long-range air defence system acquired from Russia." },
          { title: "Ballistic Missile Defence", body: "A two-tier system (exo- and endo-atmospheric interceptors) developed by DRDO to intercept incoming ballistic missiles." },
        ] },
      ],
    },
    {
      title: "Air-to-air, anti-tank and others",
      summary: null,
      blocks: [
        { type: "items", items: [
          { title: "Astra", body: "Indigenous beyond-visual-range air-to-air missile for fighters like the Su-30MKI and Tejas." },
          { title: "Nag family", body: "Anti-tank guided missiles: Nag (vehicle-mounted), HeliNa / Dhruvastra (helicopter-launched) and the man-portable MPATGM." },
          { title: "Rudram", body: "Indigenous air-launched anti-radiation missile designed to destroy enemy radars." },
          { title: "Mission Shakti (2019)", body: "India's anti-satellite (ASAT) test, which destroyed a satellite in low Earth orbit, making India the fourth country with this capability." },
        ] },
      ],
    },
  ],
};

const awards = {
  id: "awards",
  title: "Honours & awards",
  summary: "Gallantry and distinguished service awards.",
  chapters: [
    {
      title: "Wartime gallantry awards",
      summary: "For gallantry in the presence of the enemy.",
      blocks: [
        { type: "ranks", groups: [{ name: "In order of precedence", ranks: ["Param Vir Chakra (PVC)", "Maha Vir Chakra (MVC)", "Vir Chakra (VrC)"] }] },
        { type: "items", items: [
          { title: "Param Vir Chakra", body: "India's highest wartime gallantry award. The first recipient was Major Somnath Sharma (posthumous, 1947). Flying Officer Nirmal Jit Singh Sekhon (1971) is the only Air Force recipient." },
          { title: "Kargil PVC recipients", body: "Capt Vikram Batra (posthumous), Lt Manoj Kumar Pandey (posthumous), Grenadier Yogendra Singh Yadav and Rifleman Sanjay Kumar." },
        ] },
      ],
    },
    {
      title: "Peacetime gallantry awards",
      summary: "For gallantry other than in the face of the enemy.",
      blocks: [
        { type: "ranks", groups: [{ name: "In order of precedence", ranks: ["Ashoka Chakra", "Kirti Chakra", "Shaurya Chakra"] }] },
        { type: "text", text: "These can also be awarded to civilians and police personnel." },
      ],
    },
    {
      title: "Service-specific and distinguished service medals",
      summary: null,
      blocks: [
        { type: "items", items: [
          { title: "Sena / Nao Sena / Vayu Sena Medal", body: "Awarded for gallantry or distinguished service in the Army, Navy and Air Force respectively." },
          { title: "Distinguished service (peacetime)", body: "Param Vishisht Seva Medal (PVSM), Ati Vishisht Seva Medal (AVSM), Vishisht Seva Medal (VSM)." },
          { title: "Distinguished service (operational)", body: "Sarvottam Yudh Seva Medal, Uttam Yudh Seva Medal, Yudh Seva Medal." },
          { title: "Mention-in-Despatches", body: "Recognises distinguished or meritorious service in operational areas." },
        ] },
      ],
    },
  ],
};

// ------------------------------------------------------------------- lecturette clean-up
const fixes = {
  "cyber spaying": "Cyber espionage",
  "Swatch bharat mission": "Swachh Bharat Mission",
  "FATA": "FATF and terror financing",
  "5th gen..Fighter": null, // duplicate of next-generation fighter aircraft
  "INDIA-MIDDLE EAST RELATION": "India–Middle East relations",
  "Anti-china issues": null, // merged into India–China relations
  "GOOGLE": "Big Tech and India",
  "MY FAVORITE BOOK": "My favourite book",
  "INDIAN EDUCATION SYSTEM": "The Indian education system",
  "INSTC": "INSTC (International North–South Transport Corridor)",
  "AI": "Artificial intelligence",
  "Future next generation fighter aircraft": "Next-generation fighter aircraft",
  "India China Relations": "India–China relations",
  "Smart phone": "Smartphones",
};
const tidy = (arr) =>
  arr
    .map((t) => (t in fixes ? fixes[t] : t))
    .filter(Boolean)
    .map((t) => t.charAt(0).toUpperCase() + t.slice(1));

// ------------------------------------------------------------------- interview extras
const ciqs = {
  id: "ciqs",
  title: "Comprehensive Information Questions (CIQs)",
  summary: "The long, multi-part questions interviewing officers ask.",
  chapters: [
    { title: "Education & background", summary: null, blocks: [{ type: "bullets", bullets: [
      "Personal: where you belong, your state and district (and what they're known for), and your journey to the SSB.",
      "Academics: class 10 onwards — marks, subjects, favourite and least favourite teachers and subjects, and why.",
      "Activities: extra-curriculars, games, sports and achievements.",
      "Friends: your friend circle in school and college, and why certain friends are close.",
      "Career: why the Armed Forces, and your alternative options.",
    ] }] },
    { title: "Family & social life", summary: null, blocks: [{ type: "bullets", bullets: [
      "Parents' and siblings' occupations and education; time you spend together; your role at home.",
      "Role models; qualities you got from your parents; what friends and parents think of you.",
      "How you manage pocket money or salary.",
    ] }] },
    { title: "Hobbies & routine", summary: null, blocks: [{ type: "bullets", bullets: [
      "Your routine on working days vs. holidays; how you use TV, phone and internet.",
      "Hobbies in depth — e.g. if trekking, how you prepare and how you handled a difficult moment on a trek.",
    ] }] },
    { title: "Work & crisis handling", summary: null, blocks: [{ type: "bullets", bullets: [
      "If working: your organisation, responsibilities, projects and what you've learned.",
      "Difficult situations you've handled, and your biggest achievements so far.",
    ] }, { type: "tips", title: "How to answer", bullets: [
      "Answer every part in order — count the parts on your fingers if needed.",
      "Be specific and truthful; officers cross-check with your PIQ.",
      "Stay calm and cheerful; it's a conversation, not an interrogation.",
    ] }] },
  ],
};

const interviewTips = {
  id: "interview-tips",
  title: "Guidelines & tips",
  summary: "How the interview is assessed and how to conduct yourself.",
  chapters: [
    { title: "What the officer looks for", summary: null, blocks: [{ type: "text", text: "The interviewing officer assesses the same 15 Officer Like Qualities as the psychologist and GTO. Consistency across all three techniques matters more than any single brilliant answer." }] },
    { title: "Answering style", summary: null, blocks: [{ type: "bullets", bullets: [
      "Be logical, truthful and positive. Never lie — it is easily caught and costly.",
      "If you don't know something, say so politely.",
      "Be natural, attentive and cheerful; smile and keep eye contact.",
    ] }] },
    { title: "Rapid-fire questions", summary: null, blocks: [{ type: "text", text: "When several questions come at once, keep track of them (fingers help) and answer each one in order. This tests effective intelligence, reasoning, power of expression and confidence." }] },
    { title: "Closing the interview", summary: null, blocks: [{ type: "text", text: "When asked if you have any questions, a polite \"No, sir, thank you\" is fine — or ask a sincere, relevant question. Never ask about your performance or result." }] },
  ],
};

// ------------------------------------------------------------------- assemble
const svc = L.service;
const learn = {
  version: 1,
  sections: [
    { id: "procedure", title: "The 5-day SSB procedure", subtitle: "Reporting to conference, day by day", topics: L.procedure.map((t) => taskTopic(t)) },
    { id: "screening", title: "Screening", subtitle: "OIR and PPDT", topics: screening },
    {
      id: "psychology", title: "Psychology tests", subtitle: "TAT, WAT, SRT, SD",
      topics: L.psychology.map((t) => taskTopic(t, { practice: (t.title.match(/\((TAT|WAT|SRT|SDT)\)/) || [])[1] ?? null })),
    },
    { id: "gto", title: "GTO tasks", subtitle: "GD, GPE, PGT, HGT, IO, CT, FGT", topics: L.gto.map((t) => taskTopic(t)) },
    {
      id: "interview", title: "Personal interview", subtitle: "28-topic guide, CIQs, SWOT",
      topics: [
        { id: "interview-guide", title: "Complete interview guide", summary: "28 topics officers commonly cover.", chapters: svc.INTERVIEW_GUIDE.map(chapter) },
        ciqs,
        interviewTips,
        { id: "swot", title: "SWOT & self-analysis", summary: "Know yourself before the officer does.", chapters: svc.SWOT.map(chapter) },
      ],
    },
    { id: "olq", title: "Officer Like Qualities", subtitle: "15 OLQs + self-assessment", topics: [{ id: "olqs", title: "The 15 OLQs", summary: "The four factors the SSB assesses.", chapters: L.olq.map(chapter) }] },
    {
      id: "forces", title: "Forces knowledge", subtitle: "Army, Navy, IAF, missiles, awards",
      topics: [
        { id: "army", title: "Indian Army", summary: "Mission, history, organisation, ranks, equipment.", chapters: svc.Army.map(chapter) },
        { id: "navy", title: "Indian Navy", summary: "Mission, history, fleets, ranks, assets.", chapters: svc.Navy.map(chapter) },
        { id: "air-force", title: "Indian Air Force", summary: "Mission, history, commands, ranks, aircraft.", chapters: svc.AirForce.map(chapter) },
        missiles,
        awards,
        { id: "general", title: "General knowledge & science", summary: null, chapters: svc.General.map(chapter) },
        { id: "medical", title: "Professional medical knowledge", summary: null, chapters: svc.Medical.map(chapter) },
      ],
    },
    {
      id: "lecturette", title: "Lecturette topics", subtitle: "Grouped by difficulty",
      topics: [{
        id: "lecturette-topics", title: "Lecturette topics", summary: "You pick one of four topics and speak for 3 minutes after 3 minutes of preparation.",
        chapters: [
          { title: "Advanced", summary: "International relations, policy, technology.", blocks: [{ type: "bullets", bullets: tidy(L.lecturette.high) }] },
          { title: "Moderate", summary: "Current affairs and society.", blocks: [{ type: "bullets", bullets: tidy(L.lecturette.moderate) }] },
          { title: "Easy", summary: "Everyday topics to warm up with.", blocks: [{ type: "bullets", bullets: tidy(L.lecturette.low) }] },
          { title: "How to deliver", summary: null, blocks: [{ type: "tips", title: "Tips", bullets: [
            "Structure: introduction, 2–3 main points, conclusion.",
            "Use your 3 minutes of preparation to jot keywords, not full sentences.",
            "Speak to the whole group, not just the GTO.",
            "Finish on time with a crisp conclusion.",
          ] }] },
        ],
      }],
    },
  ],
};

// Basic validation
for (const s of learn.sections) for (const t of s.topics) {
  if (!t.id || !t.title || !Array.isArray(t.chapters) || t.chapters.length === 0) throw new Error("bad topic in " + s.id + ": " + t.title);
}
fs.writeFileSync(outFile, JSON.stringify(learn));
console.log(learn.sections.map((s) => `${s.id}:${s.topics.length}`).join("  "), "bytes", fs.statSync(outFile).size);
