/* The search box and the filters of the list pages: only the matching table rows stay visible.
   A page can have more than one filter (for example the status and the role of a staff member); a row must match all. */
(function () {
    var input = document.querySelector('[data-table-search]');
    if (!input) { return; }

    var rows = Array.prototype.slice.call(document.querySelectorAll('.content table tbody tr'));
    var sections = Array.prototype.slice.call(document.querySelectorAll('.audit-section'));
    var none = document.querySelector('[data-table-search-none]');
    var filters = Array.prototype.slice.call(document.querySelectorAll('[data-table-filter]'));
    // Date boxes: data-table-date is the column that holds the time ("12 Nov 2026 09:14:03"), data-date-bound is from or to.
    var dates = Array.prototype.slice.call(document.querySelectorAll('[data-table-date]'));
    var MONTHS = { Jan: 1, Feb: 2, Mar: 3, Apr: 4, May: 5, Jun: 6, Jul: 7, Aug: 8, Sep: 9, Oct: 10, Nov: 11, Dec: 12 };

    // The day of a row as 2026-11-12, or null when the text is not in that form (such a row is never hidden by a date).
    function rowDay(row, column) {
        var found = /^(\d{1,2}) ([A-Za-z]{3}) (\d{4})/.exec(row.cells[column].textContent.trim());
        if (!found || !MONTHS[found[2]]) { return null; }
        var two = function (n) { return (n < 10 ? '0' : '') + n; };
        return found[3] + '-' + two(MONTHS[found[2]]) + '-' + two(Number(found[1]));
    }

    function insideDates(row) {
        return dates.every(function (box) {
            if (!box.value) { return true; }
            var day = rowDay(row, Number(box.getAttribute('data-table-date')));
            if (day === null) { return true; }
            return box.getAttribute('data-date-bound') === 'to' ? day <= box.value : day >= box.value;
        });
    }

    function sectionTitle(section) {
        return section.querySelector('h2').textContent.replace(/\s*\(\d+\)\s*$/, '').trim();
    }

    // The value of one filter for one row: its section title, or the text of the chosen column.
    function filterValue(filter, row) {
        var column = filter.getAttribute('data-table-filter');
        if (column === 'sections') { return sectionTitle(row.closest('.audit-section')); }
        return row.cells[Number(column)].textContent.trim();
    }

    filters.forEach(function (filter) {
        var all = document.createElement('option');
        all.value = '';
        all.textContent = filter.getAttribute('data-all-label');
        filter.appendChild(all);
        var values = rows.map(function (row) { return filterValue(filter, row); })
            .filter(function (value, i, list) { return list.indexOf(value) === i; }).sort();
        values.forEach(function (value) {
            var option = document.createElement('option');
            option.value = value;
            option.textContent = value;
            filter.appendChild(option);
        });
        filter.addEventListener('change', apply);
    });

    // A list that refreshes itself (the Cards and Fraud requests) replaces its rows, so the rows are read again each time.
    function currentRows() {
        return Array.prototype.slice.call(document.querySelectorAll('.content table tbody tr'));
    }

    function apply() {
        var words = input.value.toLowerCase().trim().split(/\s+/).filter(Boolean);
        var shown = 0;
        currentRows().forEach(function (row) {
            var text = row.textContent.toLowerCase();
            var match = words.every(function (word) { return text.indexOf(word) !== -1; })
                && filters.every(function (filter) { return !filter.value || filterValue(filter, row) === filter.value; })
                && insideDates(row);
            row.hidden = !match;
            if (match) { shown++; }
        });
        sections.forEach(function (section) {
            section.hidden = !section.querySelector('tbody tr:not([hidden])');
        });
        if (none) { none.hidden = shown > 0 || currentRows().length === 0; }
    }

    input.addEventListener('input', apply);
    dates.forEach(function (box) { box.addEventListener('change', apply); });
})();
