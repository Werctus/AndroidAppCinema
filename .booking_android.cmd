@echo off
set "JAVA_HOME=C:\Users\user\.jdks\openjdk-25"
set "JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Dnet.bytebuddy.experimental=true -javaagent:C:\Users\user\.gradle\caches\modules-2\files-2.1\net.bytebuddy\byte-buddy-agent\1.14.6\46e2545d7a97b6ccb195621650c5957279eb4812\byte-buddy-agent-1.14.6.jar"
call gradlew.bat :app:assembleDebug :app:testDebugUnitTest --tests *SeatSelectionViewModelTest --tests *ProfileViewModelTest --tests *BookingRepositoryTest --offline --no-daemon --no-watch-fs --max-workers=1 --no-configuration-cache -I .booking_test_memory.gradle "-Dorg.gradle.jvmargs=-Xms48m -Xmx620m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -XX:ReservedCodeCacheSize=64m -Xss512k -Dfile.encoding=UTF-8" -Pkotlin.compiler.execution.strategy=in-process
exit /b %ERRORLEVEL%
