/* Draws "Cases per day" as one line per problem type. Without this script the page keeps the bars. */
(function () {
    var plot = document.querySelector('.ops-plot[data-max]');
    if (!plot) { return; }

    var NS = 'http://www.w3.org/2000/svg';
    var area = plot.querySelector('.ops-area');
    var cols = Array.prototype.slice.call(plot.querySelectorAll('.ops-col'));
    var max = Number(plot.getAttribute('data-max')) || 1;
    var series = [
        { key: 'lost', color: 'var(--ops-lost)' },
        { key: 'held', color: 'var(--ops-held)' },
        { key: 'auto', color: 'var(--ops-auto)' }
    ];

    function node(name, attributes) {
        var element = document.createElementNS(NS, name);
        Object.keys(attributes).forEach(function (key) { element.setAttribute(key, attributes[key]); });
        return element;
    }

    function draw() {
        var old = area.querySelector('svg.ops-line-chart');
        if (old) { old.remove(); }

        var height = plot.querySelector('.ops-bar').offsetHeight;
        var width = area.clientWidth;
        var box = area.getBoundingClientRect();
        var svg = node('svg', { 'class': 'ops-line-chart', width: width, height: height, 'aria-hidden': 'true' });
        svg.appendChild(node('line', { x1: 0, x2: width, y1: height - 1, y2: height - 1, stroke: 'var(--ops-grid)', 'stroke-width': 2 }));

        var centers = cols.map(function (col) {
            var rect = col.getBoundingClientRect();
            return rect.left - box.left + rect.width / 2;
        });

        series.forEach(function (one) {
            var points = cols.map(function (col, i) {
                var value = Number(col.getAttribute('data-' + one.key)) || 0;
                return { x: centers[i], y: height - 2 - (value / max) * (height - 8), value: value };
            });
            svg.appendChild(node('polyline', {
                points: points.map(function (p) { return p.x + ',' + p.y; }).join(' '),
                fill: 'none', stroke: one.color, 'stroke-width': 2.5, 'stroke-linejoin': 'round', 'stroke-linecap': 'round'
            }));
            points.filter(function (p) { return p.value > 0; }).forEach(function (p) {
                svg.appendChild(node('circle', { cx: p.x, cy: p.y, r: 4, fill: '#ffffff', stroke: one.color, 'stroke-width': 2.5 }));
            });
        });
        area.appendChild(svg);
    }

    plot.classList.add('ops-as-lines');
    draw();
    window.addEventListener('resize', draw);
})();
