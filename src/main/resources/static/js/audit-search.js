/* The search box and the filter of the audit log pages: only the matching table rows stay visible. */
(function () {
    var input = document.querySelector('[data-table-search]');
    if (!input) { return; }

    var rows = Array.prototype.slice.call(document.querySelectorAll('.content table tbody tr'));
    var sections = Array.prototype.slice.call(document.querySelectorAll('.audit-section'));
    var none = document.querySelector('[data-table-search-none]');
    var filter = document.querySelector('[data-table-filter]');
    var bySection = filter && filter.getAttribute('data-table-filter') === 'sections';

    function sectionTitle(section) {
        return section.querySelector('h2').textContent.replace(/\s*\(\d+\)\s*$/, '').trim();
    }

    // The value of the filter for one row: its section title, or the text of the chosen column.
    function filterValue(row) {
        if (bySection) { return sectionTitle(row.closest('.audit-section')); }
        return row.cells[Number(filter.getAttribute('data-table-filter'))].textContent.trim();
    }

    if (filter) {
        var all = document.createElement('option');
        all.value = '';
        all.textContent = filter.getAttribute('data-all-label');
        filter.appendChild(all);
        var values = rows.map(filterValue).filter(function (value, i, list) { return list.indexOf(value) === i; }).sort();
        values.forEach(function (value) {
            var option = document.createElement('option');
            option.value = value;
            option.textContent = value;
            filter.appendChild(option);
        });
    }

    function apply() {
        var words = input.value.toLowerCase().trim().split(/\s+/).filter(Boolean);
        var chosen = filter ? filter.value : '';
        var shown = 0;
        rows.forEach(function (row) {
            var text = row.textContent.toLowerCase();
            var match = words.every(function (word) { return text.indexOf(word) !== -1; })
                && (!chosen || filterValue(row) === chosen);
            row.hidden = !match;
            if (match) { shown++; }
        });
        sections.forEach(function (section) {
            section.hidden = !section.querySelector('tbody tr:not([hidden])');
        });
        none.hidden = shown > 0;
    }

    input.addEventListener('input', apply);
    if (filter) { filter.addEventListener('change', apply); }
})();
