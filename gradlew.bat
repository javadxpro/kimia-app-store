@rem Gradle startup script for Windows
@echo off
set DIRNAME=%~dp0
set APP_BASE_NAME=%~n0
set CLASSPATH=%DIRNAME%gradle\wrapper\gradle-wrapper.jar
if defined GRADLE_HOME goto findGradleHome
set GRADLE_HOME=%DIRNAME%gradle
:findGradleHome
if exist "%GRADLE_HOME%\bin\gradle.bat" goto execute
"%JAVA_HOME%\bin\java.exe" -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %*
goto end
:execute
"%GRADLE_HOME%\bin\gradle.bat" %*
:end
