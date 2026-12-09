# তোমাকে যা করতে হবে (বাংলায়)

এই zip-এ সব code, test, script আর document আছে। কিন্তু কিছু কাজ শুধু তুমি নিজের laptop-এ করতে পারবে।

## ১. Build আর test চালাও (সবার আগে)

```bash
cd agentgate
mvn verify
```

- Docker চালু থাকতে হবে (test-এ Testcontainers দিয়ে PostgreSQL চলে)।
- যেখানে বানানো হয়েছে সেখানে Maven Central block ছিল, তাই code কখনো compile হয়নি। ছোটখাটো
  compile error আসতে পারে। Error message টা কপি করে Claude-কে দাও, ঠিক করে দেবে।
- সবচেয়ে সম্ভাব্য জায়গা: `pom.xml`-এর version (springdoc `3.0.0`, `spring-boot-starter-opentelemetry`,
  `testcontainers-postgresql`) আর `PolicyAuthorizationManager.authorize(...)`-এর signature।

## ২. পুরো system চালাও

```bash
cp .env.example .env          # .env-এ সব password বদলাও
docker compose up -d --build
python3 scripts/bootstrap.py
python3 qa/demo_flows.py      # FR1–FR10 একে একে দেখায়
```

Browser-এ খোলো: http://localhost:8080/

## ৩. QA মাপো আর ফলাফল লেখো (C9)

```bash
./qa/run_all.sh
```

- ফলাফল `qa/results/`-এ জমা হবে।
- সংখ্যাগুলো `docs/evidence-report.md`-এ বসাও।
- ADR গুলোর `TODO(evidence)` জায়গায় আসল সংখ্যা বসাও। অনুমান করে লিখবে না।
- কোনো run fail করলে সেটাও লিখবে, আর কী বদলে ঠিক করলে সেটাও (course এটা চায়)।
- QA5: একজন classmate-কে দিয়ে `qa/QA5-adoption-guide.md` follow করাও, stopwatch-এ সময় মাপো।

## ৪. Git history (C11)

একটা বড় commit-এ সব দিলে নম্বর কাটবে। কাজটা ছোট ছোট commit-এ ভাগ করো, যেমন:
migration → registry → policy → approval → audit → limits → kill switch → MCP → tests → docs।

## ৫. AI usage log (C11)

`docs/ai-usage-log.md`-এ এই session-এর আসল ঘটনাগুলো লেখা আছে। নিজের ঘটনা যোগ করো
(যেমন build করতে গিয়ে যে error পেয়েছ), আর সৎভাবে লেখো কোন অংশ AI বানিয়েছে।

## ৬. Live defence-এর প্রস্তুতি (C12)

অন্তত এগুলো নিজের মুখে বোঝাতে পারতে হবে:
- `GatewayService` কীভাবে guard chain চালায় (`CallGuard`, `@Order`)
- একটা নতুন guard কীভাবে যোগ করবে (শুধু নতুন class)
- Approval state machine (`ApprovalState`)
- Audit hash chain কীভাবে tamper ধরে (`AuditHasher`, `AuditService.verify`)
- একটা ADR পুরোটা (যেমন ADR-0003 বা ADR-0005)

## ৭. একটা সিদ্ধান্ত তোমার

Course-এ "Spring AI MCP starter" ব্যবহারের কথা আছে। এখানে MCP endpoint নিজে লেখা হয়েছে, কারণ
প্রতিটা agent আলাদা tool list পায় (ADR-0002-তে কারণ লেখা)। Instructor যদি starter বাধ্যতামূলক
বলেন, তাহলে জানাও। `GatewayService` না বদলেই সেটা যোগ করা যায়।
