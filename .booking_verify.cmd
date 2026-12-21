@echo off
set "JAVA_HOME=C:\Users\user\.jdks\openjdk-25"
set "MAVEN_OPTS=-Xms48m -Xmx480m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -Dnet.bytebuddy.experimental=true -javaagent:C:\Users\user\.m2\repository\org\mockito\mockito-core\5.22.0\mockito-core-5.22.0.jar"
call C:\Users\user\.m2\wrapper\dists\apache-maven-3.9.16-bin\5grr65jo27hi51sujmtcldfovl\apache-maven-3.9.16\bin\mvn.cmd -o -f C:\Users\user\Desktop\CourseWork\SpringCourseWork\pom.xml -DforkCount=0 test
exit /b %ERRORLEVEL%
