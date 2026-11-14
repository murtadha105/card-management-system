/*
 * Filters of a transaction table (presentation only, nothing is sent to the server):
 * result, type, and a date range. A page can hold several tables; each one has its own filter bar.
 *
 * Markup: a container with data-tx-scope holds a bar with [data-tx-filters] and one table.
 * In the bar: <select data-col="4" data-all-label="..."> builds its options from that column of the table,
 * <input type="date" data-col="0" data-bound="from|to"> filters by the day of the time column,
 * a button with data-reset clears everything, and [data-tx-none] shows when no row matches.
 */
(function () {
    var MONTHS = { Jan: 1, Feb: 2, Mar: 3, Apr: 4, May: 5, Jun: 6, Jul: 7, Aug: 8, Sep: 9, Oct: 10, Nov: 11, Dec: 12 };

    function two(n) { return (n < 10 ? '0' : '') + n; }

    // "12 Nov 11:27" or "26 Oct 2026 10:00" -> 2026-11-12. Without a year: the latest such day that is not in the future.
    function dayOf(text) {
        var m = /^\s*(\d{1,2}) ([A-Za-z]{3})(?: (\d{4}))?/.exec(text);
        if (!m || !MONTHS[m[2]]) { return null; }
        var now = new Date();
        var year = m[3] ? Number(m[3]) : now.getFullYear();
        var date = new Date(year, MONTHS[m[2]] - 1, Number(m[1]));
        if (!m[3] && date.getTime() > now.getTime() + 24 * 3600 * 1000) { year -= 1; }
        return year + '-' + two(MONTHS[m[2]]) + '-' + two(Number(m[1]));
    }

    // The text of a cell; for the result column the badge only (the cell may also hold a note or a button).
    function valueOf(cell) {
        var badge = cell.querySelector('.badge');
        return (badge || cell).textContent.trim();
    }

    function setup(scope) {
        var bar = scope.querySelector('[data-tx-filters]');
        var table = scope.querySelector('table');
        if (!bar || !table) { return; }
        var rows = Array.prototype.slice.call(table.querySelectorAll('tbody tr'));
        var none = bar.querySelector('[data-tx-none]');
        var selects = Array.prototype.slice.call(bar.querySelectorAll('select[data-col]'));
        var dates = Array.prototype.slice.call(bar.querySelectorAll('input[type=date][data-col]'));

        selects.forEach(function (select) {
            var column = Number(select.getAttribute('data-col'));
            var all = document.createElement('option');
            all.value = '';
            all.textContent = select.getAttribute('data-all-label');
            select.appendChild(all);
            rows.map(function (row) { return valueOf(row.cells[column]); })
                .filter(function (value, i, list) { return value && list.indexOf(value) === i; })
                .sort()
                .forEach(function (value) {
                    var option = document.createElement('option');
                    option.value = value;
                    option.textContent = value;
                    select.appendChild(option);
                });
            select.addEventListener('change', apply);
        });
        dates.forEach(function (box) { box.addEventListener('change', apply); });

        var reset = bar.querySelector('[data-reset]');
        if (reset) {
            reset.addEventListener('click', function () {
                selects.forEach(function (select) { select.value = ''; });
                dates.forEach(function (box) { box.value = ''; });
                apply();
            });
        }

        function apply() {
            var shown = 0;
            rows.forEach(function (row) {
                var ok = selects.every(function (select) {
                    return !select.value || valueOf(row.cells[Number(select.getAttribute('data-col'))]) === select.value;
                }) && dates.every(function (box) {
                    if (!box.value) { return true; }
                    var day = dayOf(row.cells[Number(box.getAttribute('data-col'))].textContent);
                    if (day === null) { return true; }
                    return box.getAttribute('data-bound') === 'to' ? day <= box.value : day >= box.value;
                });
                row.hidden = !ok;
                if (ok) { shown++; }
            });
            if (none) { none.hidden = shown > 0; }
        }
    }

    Array.prototype.forEach.call(document.querySelectorAll('[data-tx-scope]'), setup);
})();
