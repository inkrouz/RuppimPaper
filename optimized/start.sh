#!/bin/sh
# Java 25. Память: RAM=4G ./start.sh (оставь системе 1-2 ГБ сверх этого)
RAM="${RAM:-4G}"
exec java -Xms1G -Xmx"$RAM" \
  -XX:+UseG1GC -XX:MaxGCPauseMillis=100 -XX:+ParallelRefProcEnabled \
  -XX:+DisableExplicitGC -XX:+PerfDisableSharedMem \
  -XX:+UseStringDeduplication -XX:+UseCompactObjectHeaders \
  -Xlog:disable -Xlog:all=warning \
  -jar server.jar --nogui
