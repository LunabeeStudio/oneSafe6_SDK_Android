from collections.abc import Sequence

from rich.text import Text
from textual import on
from textual.app import ComposeResult
from textual.binding import Binding
from textual.containers import Vertical, VerticalScroll
from textual.screen import ModalScreen
from textual.widgets import Button, Input, Label, OptionList, Static
from textual.widgets.option_list import Option

from os6.android.core import ActionRequest, CatalogAction, CatalogParam, Refused
from os6.tui import model

NO_MATCH = "no matching action"

_MODAL_CSS = """
    ActionPicker, ParamForm { align: center middle; }
    #picker, #form { width: 80%; height: auto; max-height: 80%; border: round $primary;
        background: $surface; padding: 0 1; }
    #picker-list { height: 20; }
    #form-error { color: $error; }
"""


class ActionPicker(ModalScreen[CatalogAction | None]):
    """Filterable list of the catalog; dismisses with the picked action, or None on Escape."""

    DEFAULT_CSS = _MODAL_CSS
    BINDINGS = [
        Binding("escape", "dismiss_picker", "Cancel", show=False),
        Binding("up", "move(-1)", show=False),
        Binding("down", "move(1)", show=False),
    ]

    def __init__(self, catalog: Sequence[CatalogAction]) -> None:
        super().__init__()
        self._catalog = list(catalog)
        self._shown: list[CatalogAction] = []

    def compose(self) -> ComposeResult:
        with Vertical(id="picker"):
            yield Input(placeholder="filter actions", id="picker-filter")
            yield OptionList(id="picker-list")

    def on_mount(self) -> None:
        self.query_one("#picker").border_title = "Dev action"
        self._show("")

    def action_dismiss_picker(self) -> None:
        self.dismiss(None)

    def action_move(self, step: int) -> None:
        options = self.query_one("#picker-list", OptionList)
        if step < 0:
            options.action_cursor_up()
        else:
            options.action_cursor_down()

    @on(Input.Changed, "#picker-filter")
    def _on_filter_changed(self, event: Input.Changed) -> None:
        self._show(event.value)

    @on(Input.Submitted, "#picker-filter")
    def _on_filter_submitted(self) -> None:
        index = self.query_one("#picker-list", OptionList).highlighted
        if index is not None and index < len(self._shown):
            self.dismiss(self._shown[index])

    @on(OptionList.OptionSelected, "#picker-list")
    def _on_option_selected(self, event: OptionList.OptionSelected) -> None:
        if event.option_index < len(self._shown):
            self.dismiss(self._shown[event.option_index])

    def _show(self, text: str) -> None:
        self._shown = model.filter_actions(self._catalog, text)
        options = self.query_one("#picker-list", OptionList)
        options.clear_options()
        if self._shown:
            options.add_options([Option(Text(f"{a.id}  {a.doc}")) for a in self._shown])
            options.highlighted = model.initial_highlight(self._shown, text)
        else:
            options.add_option(Option(Text(NO_MATCH), disabled=True))


class ParamForm(ModalScreen[ActionRequest | None]):
    """One field per param, secret ones masked; dismisses with the request, or None on Escape."""

    DEFAULT_CSS = _MODAL_CSS
    BINDINGS = [Binding("escape", "cancel", "Cancel", show=False)]

    def __init__(self, action: CatalogAction) -> None:
        super().__init__()
        self._action = action

    def compose(self) -> ComposeResult:
        with VerticalScroll(id="form"):
            for index, param in enumerate(self._action.params):
                yield Label(Text(_label(param)))
                yield Input(password=param.secret, id=f"param-{index}")
            yield Static("", id="form-error", markup=False)
            yield Button("Run", id="form-run")

    def on_mount(self) -> None:
        self.query_one("#form").border_title = self._action.id
        self.query(Input).first().focus()

    def action_cancel(self) -> None:
        self.dismiss(None)

    @on(Input.Submitted)
    def _on_field_submitted(self, event: Input.Submitted) -> None:
        fields = list(self.query(Input))
        if event.input is fields[-1]:
            self._submit()
        else:
            fields[fields.index(event.input) + 1].focus()

    @on(Button.Pressed, "#form-run")
    def _on_run_pressed(self) -> None:
        self._submit()

    def _submit(self) -> None:
        values = {
            param.name: self.query_one(f"#param-{index}", Input).value
            for index, param in enumerate(self._action.params)
        }
        built = model.build_request(self._action, values)
        if isinstance(built, Refused):
            self.query_one("#form-error", Static).update(built.message)
        else:
            self.dismiss(built)


def _label(param: CatalogParam) -> str:
    requirement = "required" if param.required else "optional"
    return f"{param.name} ({requirement}) {param.doc}"
