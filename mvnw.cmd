@ECHO OFF
SETLOCAL
SET BASE_DIR=%~dp0
IF "%BASE_DIR:~-1%"=="\" SET BASE_DIR=%BASE_DIR:~0,-1%
SET WRAPPER_JAR=%BASE_DIR%\.mvn\wrapper\maven-wrapper.jar
IF NOT EXIST "%WRAPPER_JAR%" (
  ECHO Maven Wrapper jar not found. See .mvn\wrapper\maven-wrapper.properties
  ECHO for the wrapperUrl to download it manually ^(requires internet access^).
  EXIT /B 1
)
IF DEFINED JAVA_HOME (
  SET JAVA_BIN=%JAVA_HOME%\bin\java
) ELSE (
  SET JAVA_BIN=java
)
REM -Dmaven.multiModuleProjectDirectory is required by Maven's launcher;
REM the official mvnw.cmd sets it to the project base directory.
"%JAVA_BIN%" "-Dmaven.multiModuleProjectDirectory=%BASE_DIR%" -cp "%WRAPPER_JAR%" org.apache.maven.wrapper.MavenWrapperMain %*
EXIT /B %ERRORLEVEL%
