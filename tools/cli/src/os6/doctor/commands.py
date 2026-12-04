import typer

from os6.doctor import core, system

app = typer.Typer()


@app.command()
def doctor() -> None:
    """Check the tools a build needs: git, JDK 21, Android SDK, adb, gradlew, uv."""
    checks = system.run_checks()
    for row in core.report(checks):
        typer.echo(row)
    code = core.exit_code(checks)
    if code:
        raise typer.Exit(code=code)
