//#region node_modules/@lit/reactive-element/css-tag.js
var e = globalThis, t = e.ShadowRoot && (e.ShadyCSS === void 0 || e.ShadyCSS.nativeShadow) && "adoptedStyleSheets" in Document.prototype && "replace" in CSSStyleSheet.prototype, n = Symbol(), r = /* @__PURE__ */ new WeakMap(), i = class {
	constructor(e, t, r) {
		if (this._$cssResult$ = !0, r !== n) throw Error("CSSResult is not constructable. Use `unsafeCSS` or `css` instead.");
		this.cssText = e, this.t = t;
	}
	get styleSheet() {
		let e = this.o, n = this.t;
		if (t && e === void 0) {
			let t = n !== void 0 && n.length === 1;
			t && (e = r.get(n)), e === void 0 && ((this.o = e = new CSSStyleSheet()).replaceSync(this.cssText), t && r.set(n, e));
		}
		return e;
	}
	toString() {
		return this.cssText;
	}
}, a = (e) => new i(typeof e == "string" ? e : e + "", void 0, n), o = (e, ...t) => new i(e.length === 1 ? e[0] : t.reduce((t, n, r) => t + ((e) => {
	if (!0 === e._$cssResult$) return e.cssText;
	if (typeof e == "number") return e;
	throw Error("Value passed to 'css' function must be a 'css' function result: " + e + ". Use 'unsafeCSS' to pass non-literal values, but take care to ensure page security.");
})(n) + e[r + 1], e[0]), e, n), s = (n, r) => {
	if (t) n.adoptedStyleSheets = r.map((e) => e instanceof CSSStyleSheet ? e : e.styleSheet);
	else for (let t of r) {
		let r = document.createElement("style"), i = e.litNonce;
		i !== void 0 && r.setAttribute("nonce", i), r.textContent = t.cssText, n.appendChild(r);
	}
}, c = t ? (e) => e : (e) => e instanceof CSSStyleSheet ? ((e) => {
	let t = "";
	for (let n of e.cssRules) t += n.cssText;
	return a(t);
})(e) : e, { is: l, defineProperty: u, getOwnPropertyDescriptor: d, getOwnPropertyNames: f, getOwnPropertySymbols: p, getPrototypeOf: m } = Object, h = globalThis, g = h.trustedTypes, ee = g ? g.emptyScript : "", te = h.reactiveElementPolyfillSupport, _ = (e, t) => e, v = {
	toAttribute(e, t) {
		switch (t) {
			case Boolean:
				e = e ? ee : null;
				break;
			case Object:
			case Array: e = e == null ? e : JSON.stringify(e);
		}
		return e;
	},
	fromAttribute(e, t) {
		let n = e;
		switch (t) {
			case Boolean:
				n = e !== null;
				break;
			case Number:
				n = e === null ? null : Number(e);
				break;
			case Object:
			case Array: try {
				n = JSON.parse(e);
			} catch {
				n = null;
			}
		}
		return n;
	}
}, ne = (e, t) => !l(e, t), re = {
	attribute: !0,
	type: String,
	converter: v,
	reflect: !1,
	useDefault: !1,
	hasChanged: ne
};
Symbol.metadata ??= Symbol("metadata"), h.litPropertyMetadata ??= /* @__PURE__ */ new WeakMap();
var y = class extends HTMLElement {
	static addInitializer(e) {
		this._$Ei(), (this.l ??= []).push(e);
	}
	static get observedAttributes() {
		return this.finalize(), this._$Eh && [...this._$Eh.keys()];
	}
	static createProperty(e, t = re) {
		if (t.state && (t.attribute = !1), this._$Ei(), this.prototype.hasOwnProperty(e) && ((t = Object.create(t)).wrapped = !0), this.elementProperties.set(e, t), !t.noAccessor) {
			let n = Symbol(), r = this.getPropertyDescriptor(e, n, t);
			r !== void 0 && u(this.prototype, e, r);
		}
	}
	static getPropertyDescriptor(e, t, n) {
		let { get: r, set: i } = d(this.prototype, e) ?? {
			get() {
				return this[t];
			},
			set(e) {
				this[t] = e;
			}
		};
		return {
			get: r,
			set(t) {
				let a = r?.call(this);
				i?.call(this, t), this.requestUpdate(e, a, n);
			},
			configurable: !0,
			enumerable: !0
		};
	}
	static getPropertyOptions(e) {
		return this.elementProperties.get(e) ?? re;
	}
	static _$Ei() {
		if (this.hasOwnProperty(_("elementProperties"))) return;
		let e = m(this);
		e.finalize(), e.l !== void 0 && (this.l = [...e.l]), this.elementProperties = new Map(e.elementProperties);
	}
	static finalize() {
		if (this.hasOwnProperty(_("finalized"))) return;
		if (this.finalized = !0, this._$Ei(), this.hasOwnProperty(_("properties"))) {
			let e = this.properties, t = [...f(e), ...p(e)];
			for (let n of t) this.createProperty(n, e[n]);
		}
		let e = this[Symbol.metadata];
		if (e !== null) {
			let t = litPropertyMetadata.get(e);
			if (t !== void 0) for (let [e, n] of t) this.elementProperties.set(e, n);
		}
		this._$Eh = /* @__PURE__ */ new Map();
		for (let [e, t] of this.elementProperties) {
			let n = this._$Eu(e, t);
			n !== void 0 && this._$Eh.set(n, e);
		}
		this.elementStyles = this.finalizeStyles(this.styles);
	}
	static finalizeStyles(e) {
		let t = [];
		if (Array.isArray(e)) {
			let n = new Set(e.flat(Infinity).reverse());
			for (let e of n) t.unshift(c(e));
		} else e !== void 0 && t.push(c(e));
		return t;
	}
	static _$Eu(e, t) {
		let n = t.attribute;
		return !1 === n ? void 0 : typeof n == "string" ? n : typeof e == "string" ? e.toLowerCase() : void 0;
	}
	constructor() {
		super(), this._$Ep = void 0, this.isUpdatePending = !1, this.hasUpdated = !1, this._$Em = null, this._$Ev();
	}
	_$Ev() {
		this._$ES = new Promise((e) => this.enableUpdating = e), this._$AL = /* @__PURE__ */ new Map(), this._$E_(), this.requestUpdate(), this.constructor.l?.forEach((e) => e(this));
	}
	addController(e) {
		(this._$EO ??= /* @__PURE__ */ new Set()).add(e), this.renderRoot !== void 0 && this.isConnected && e.hostConnected?.();
	}
	removeController(e) {
		this._$EO?.delete(e);
	}
	_$E_() {
		let e = /* @__PURE__ */ new Map(), t = this.constructor.elementProperties;
		for (let n of t.keys()) this.hasOwnProperty(n) && (e.set(n, this[n]), delete this[n]);
		e.size > 0 && (this._$Ep = e);
	}
	createRenderRoot() {
		let e = this.shadowRoot ?? this.attachShadow(this.constructor.shadowRootOptions);
		return s(e, this.constructor.elementStyles), e;
	}
	connectedCallback() {
		this.renderRoot ??= this.createRenderRoot(), this.enableUpdating(!0), this._$EO?.forEach((e) => e.hostConnected?.());
	}
	enableUpdating(e) {}
	disconnectedCallback() {
		this._$EO?.forEach((e) => e.hostDisconnected?.());
	}
	attributeChangedCallback(e, t, n) {
		this._$AK(e, n);
	}
	_$ET(e, t) {
		let n = this.constructor.elementProperties.get(e), r = this.constructor._$Eu(e, n);
		if (r !== void 0 && !0 === n.reflect) {
			let i = (n.converter?.toAttribute === void 0 ? v : n.converter).toAttribute(t, n.type);
			this._$Em = e, i == null ? this.removeAttribute(r) : this.setAttribute(r, i), this._$Em = null;
		}
	}
	_$AK(e, t) {
		let n = this.constructor, r = n._$Eh.get(e);
		if (r !== void 0 && this._$Em !== r) {
			let e = n.getPropertyOptions(r), i = typeof e.converter == "function" ? { fromAttribute: e.converter } : e.converter?.fromAttribute === void 0 ? v : e.converter;
			this._$Em = r;
			let a = i.fromAttribute(t, e.type);
			this[r] = a ?? this._$Ej?.get(r) ?? a, this._$Em = null;
		}
	}
	requestUpdate(e, t, n, r = !1, i) {
		if (e !== void 0) {
			let a = this.constructor;
			if (!1 === r && (i = this[e]), n ??= a.getPropertyOptions(e), !((n.hasChanged ?? ne)(i, t) || n.useDefault && n.reflect && i === this._$Ej?.get(e) && !this.hasAttribute(a._$Eu(e, n)))) return;
			this.C(e, t, n);
		}
		!1 === this.isUpdatePending && (this._$ES = this._$EP());
	}
	C(e, t, { useDefault: n, reflect: r, wrapped: i }, a) {
		n && !(this._$Ej ??= /* @__PURE__ */ new Map()).has(e) && (this._$Ej.set(e, a ?? t ?? this[e]), !0 !== i || a !== void 0) || (this._$AL.has(e) || (this.hasUpdated || n || (t = void 0), this._$AL.set(e, t)), !0 === r && this._$Em !== e && (this._$Eq ??= /* @__PURE__ */ new Set()).add(e));
	}
	async _$EP() {
		this.isUpdatePending = !0;
		try {
			await this._$ES;
		} catch (e) {
			Promise.reject(e);
		}
		let e = this.scheduleUpdate();
		return e != null && await e, !this.isUpdatePending;
	}
	scheduleUpdate() {
		return this.performUpdate();
	}
	performUpdate() {
		if (!this.isUpdatePending) return;
		if (!this.hasUpdated) {
			if (this.renderRoot ??= this.createRenderRoot(), this._$Ep) {
				for (let [e, t] of this._$Ep) this[e] = t;
				this._$Ep = void 0;
			}
			let e = this.constructor.elementProperties;
			if (e.size > 0) for (let [t, n] of e) {
				let { wrapped: e } = n, r = this[t];
				!0 !== e || this._$AL.has(t) || r === void 0 || this.C(t, void 0, n, r);
			}
		}
		let e = !1, t = this._$AL;
		try {
			e = this.shouldUpdate(t), e ? (this.willUpdate(t), this._$EO?.forEach((e) => e.hostUpdate?.()), this.update(t)) : this._$EM();
		} catch (t) {
			throw e = !1, this._$EM(), t;
		}
		e && this._$AE(t);
	}
	willUpdate(e) {}
	_$AE(e) {
		this._$EO?.forEach((e) => e.hostUpdated?.()), this.hasUpdated || (this.hasUpdated = !0, this.firstUpdated(e)), this.updated(e);
	}
	_$EM() {
		this._$AL = /* @__PURE__ */ new Map(), this.isUpdatePending = !1;
	}
	get updateComplete() {
		return this.getUpdateComplete();
	}
	getUpdateComplete() {
		return this._$ES;
	}
	shouldUpdate(e) {
		return !0;
	}
	update(e) {
		this._$Eq &&= this._$Eq.forEach((e) => this._$ET(e, this[e])), this._$EM();
	}
	updated(e) {}
	firstUpdated(e) {}
};
y.elementStyles = [], y.shadowRootOptions = { mode: "open" }, y[_("elementProperties")] = /* @__PURE__ */ new Map(), y[_("finalized")] = /* @__PURE__ */ new Map(), te?.({ ReactiveElement: y }), (h.reactiveElementVersions ??= []).push("2.1.2");
//#endregion
//#region node_modules/lit-html/lit-html.js
var b = globalThis, ie = (e) => e, x = b.trustedTypes, ae = x ? x.createPolicy("lit-html", { createHTML: (e) => e }) : void 0, S = "$lit$", C = `lit$${Math.random().toFixed(9).slice(2)}$`, w = "?" + C, oe = `<${w}>`, T = document, E = () => T.createComment(""), D = (e) => e === null || typeof e != "object" && typeof e != "function", O = Array.isArray, se = (e) => O(e) || typeof e?.[Symbol.iterator] == "function", k = "[ 	\n\f\r]", A = /<(?:(!--|\/[^a-zA-Z])|(\/?[a-zA-Z][^>\s]*)|(\/?$))/g, ce = /-->/g, le = />/g, j = RegExp(`>|${k}(?:([^\\s"'>=/]+)(${k}*=${k}*(?:[^ \t\n\f\r"'\`<>=]|("|')|))|$)`, "g"), M = /'/g, N = /"/g, P = /^(?:script|style|textarea|title)$/i, ue = (e) => (t, ...n) => ({
	_$litType$: e,
	strings: t,
	values: n
}), F = ue(1), I = ue(2), L = Symbol.for("lit-noChange"), R = Symbol.for("lit-nothing"), de = /* @__PURE__ */ new WeakMap(), z = T.createTreeWalker(T, 129);
function fe(e, t) {
	if (!O(e) || !e.hasOwnProperty("raw")) throw Error("invalid template strings array");
	return ae === void 0 ? t : ae.createHTML(t);
}
var pe = (e, t) => {
	let n = e.length - 1, r = [], i, a = t === 2 ? "<svg>" : t === 3 ? "<math>" : "", o = A;
	for (let t = 0; t < n; t++) {
		let n = e[t], s, c, l = -1, u = 0;
		for (; u < n.length && (o.lastIndex = u, c = o.exec(n), c !== null);) u = o.lastIndex, o === A ? c[1] === "!--" ? o = ce : c[1] === void 0 ? c[2] === void 0 ? c[3] !== void 0 && (o = j) : (P.test(c[2]) && (i = RegExp("</" + c[2], "g")), o = j) : o = le : o === j ? c[0] === ">" ? (o = i ?? A, l = -1) : c[1] === void 0 ? l = -2 : (l = o.lastIndex - c[2].length, s = c[1], o = c[3] === void 0 ? j : c[3] === "\"" ? N : M) : o === N || o === M ? o = j : o === ce || o === le ? o = A : (o = j, i = void 0);
		let d = o === j && e[t + 1].startsWith("/>") ? " " : "";
		a += o === A ? n + oe : l >= 0 ? (r.push(s), n.slice(0, l) + S + n.slice(l) + C + d) : n + C + (l === -2 ? t : d);
	}
	return [fe(e, a + (e[n] || "<?>") + (t === 2 ? "</svg>" : t === 3 ? "</math>" : "")), r];
}, B = class e {
	constructor({ strings: t, _$litType$: n }, r) {
		let i;
		this.parts = [];
		let a = 0, o = 0, s = t.length - 1, c = this.parts, [l, u] = pe(t, n);
		if (this.el = e.createElement(l, r), z.currentNode = this.el.content, n === 2 || n === 3) {
			let e = this.el.content.firstChild;
			e.replaceWith(...e.childNodes);
		}
		for (; (i = z.nextNode()) !== null && c.length < s;) {
			if (i.nodeType === 1) {
				if (i.hasAttributes()) for (let e of i.getAttributeNames()) if (e.endsWith(S)) {
					let t = u[o++], n = i.getAttribute(e).split(C), r = /([.?@])?(.*)/.exec(t);
					c.push({
						type: 1,
						index: a,
						name: r[2],
						strings: n,
						ctor: r[1] === "." ? he : r[1] === "?" ? ge : r[1] === "@" ? _e : U
					}), i.removeAttribute(e);
				} else e.startsWith(C) && (c.push({
					type: 6,
					index: a
				}), i.removeAttribute(e));
				if (P.test(i.tagName)) {
					let e = i.textContent.split(C), t = e.length - 1;
					if (t > 0) {
						i.textContent = x ? x.emptyScript : "";
						for (let n = 0; n < t; n++) i.append(e[n], E()), z.nextNode(), c.push({
							type: 2,
							index: ++a
						});
						i.append(e[t], E());
					}
				}
			} else if (i.nodeType === 8) if (i.data === w) c.push({
				type: 2,
				index: a
			});
			else {
				let e = -1;
				for (; (e = i.data.indexOf(C, e + 1)) !== -1;) c.push({
					type: 7,
					index: a
				}), e += C.length - 1;
			}
			a++;
		}
	}
	static createElement(e, t) {
		let n = T.createElement("template");
		return n.innerHTML = e, n;
	}
};
function V(e, t, n = e, r) {
	if (t === L) return t;
	let i = r === void 0 ? n._$Cl : n._$Co?.[r], a = D(t) ? void 0 : t._$litDirective$;
	return i?.constructor !== a && (i?._$AO?.(!1), a === void 0 ? i = void 0 : (i = new a(e), i._$AT(e, n, r)), r === void 0 ? n._$Cl = i : (n._$Co ??= [])[r] = i), i !== void 0 && (t = V(e, i._$AS(e, t.values), i, r)), t;
}
var me = class {
	constructor(e, t) {
		this._$AV = [], this._$AN = void 0, this._$AD = e, this._$AM = t;
	}
	get parentNode() {
		return this._$AM.parentNode;
	}
	get _$AU() {
		return this._$AM._$AU;
	}
	u(e) {
		let { el: { content: t }, parts: n } = this._$AD, r = (e?.creationScope ?? T).importNode(t, !0);
		z.currentNode = r;
		let i = z.nextNode(), a = 0, o = 0, s = n[0];
		for (; s !== void 0;) {
			if (a === s.index) {
				let t;
				s.type === 2 ? t = new H(i, i.nextSibling, this, e) : s.type === 1 ? t = new s.ctor(i, s.name, s.strings, this, e) : s.type === 6 && (t = new ve(i, this, e)), this._$AV.push(t), s = n[++o];
			}
			a !== s?.index && (i = z.nextNode(), a++);
		}
		return z.currentNode = T, r;
	}
	p(e) {
		let t = 0;
		for (let n of this._$AV) n !== void 0 && (n.strings === void 0 ? n._$AI(e[t]) : (n._$AI(e, n, t), t += n.strings.length - 2)), t++;
	}
}, H = class e {
	get _$AU() {
		return this._$AM?._$AU ?? this._$Cv;
	}
	constructor(e, t, n, r) {
		this.type = 2, this._$AH = R, this._$AN = void 0, this._$AA = e, this._$AB = t, this._$AM = n, this.options = r, this._$Cv = r?.isConnected ?? !0;
	}
	get parentNode() {
		let e = this._$AA.parentNode, t = this._$AM;
		return t !== void 0 && e?.nodeType === 11 && (e = t.parentNode), e;
	}
	get startNode() {
		return this._$AA;
	}
	get endNode() {
		return this._$AB;
	}
	_$AI(e, t = this) {
		e = V(this, e, t), D(e) ? e === R || e == null || e === "" ? (this._$AH !== R && this._$AR(), this._$AH = R) : e !== this._$AH && e !== L && this._(e) : e._$litType$ === void 0 ? e.nodeType === void 0 ? se(e) ? this.k(e) : this._(e) : this.T(e) : this.$(e);
	}
	O(e) {
		return this._$AA.parentNode.insertBefore(e, this._$AB);
	}
	T(e) {
		this._$AH !== e && (this._$AR(), this._$AH = this.O(e));
	}
	_(e) {
		this._$AH !== R && D(this._$AH) ? this._$AA.nextSibling.data = e : this.T(T.createTextNode(e)), this._$AH = e;
	}
	$(e) {
		let { values: t, _$litType$: n } = e, r = typeof n == "number" ? this._$AC(e) : (n.el === void 0 && (n.el = B.createElement(fe(n.h, n.h[0]), this.options)), n);
		if (this._$AH?._$AD === r) this._$AH.p(t);
		else {
			let e = new me(r, this), n = e.u(this.options);
			e.p(t), this.T(n), this._$AH = e;
		}
	}
	_$AC(e) {
		let t = de.get(e.strings);
		return t === void 0 && de.set(e.strings, t = new B(e)), t;
	}
	k(t) {
		O(this._$AH) || (this._$AH = [], this._$AR());
		let n = this._$AH, r, i = 0;
		for (let a of t) i === n.length ? n.push(r = new e(this.O(E()), this.O(E()), this, this.options)) : r = n[i], r._$AI(a), i++;
		i < n.length && (this._$AR(r && r._$AB.nextSibling, i), n.length = i);
	}
	_$AR(e = this._$AA.nextSibling, t) {
		for (this._$AP?.(!1, !0, t); e !== this._$AB;) {
			let t = ie(e).nextSibling;
			ie(e).remove(), e = t;
		}
	}
	setConnected(e) {
		this._$AM === void 0 && (this._$Cv = e, this._$AP?.(e));
	}
}, U = class {
	get tagName() {
		return this.element.tagName;
	}
	get _$AU() {
		return this._$AM._$AU;
	}
	constructor(e, t, n, r, i) {
		this.type = 1, this._$AH = R, this._$AN = void 0, this.element = e, this.name = t, this._$AM = r, this.options = i, n.length > 2 || n[0] !== "" || n[1] !== "" ? (this._$AH = Array(n.length - 1).fill(/* @__PURE__ */ new String()), this.strings = n) : this._$AH = R;
	}
	_$AI(e, t = this, n, r) {
		let i = this.strings, a = !1;
		if (i === void 0) e = V(this, e, t, 0), a = !D(e) || e !== this._$AH && e !== L, a && (this._$AH = e);
		else {
			let r = e, o, s;
			for (e = i[0], o = 0; o < i.length - 1; o++) s = V(this, r[n + o], t, o), s === L && (s = this._$AH[o]), a ||= !D(s) || s !== this._$AH[o], s === R ? e = R : e !== R && (e += (s ?? "") + i[o + 1]), this._$AH[o] = s;
		}
		a && !r && this.j(e);
	}
	j(e) {
		e === R ? this.element.removeAttribute(this.name) : this.element.setAttribute(this.name, e ?? "");
	}
}, he = class extends U {
	constructor() {
		super(...arguments), this.type = 3;
	}
	j(e) {
		this.element[this.name] = e === R ? void 0 : e;
	}
}, ge = class extends U {
	constructor() {
		super(...arguments), this.type = 4;
	}
	j(e) {
		this.element.toggleAttribute(this.name, !!e && e !== R);
	}
}, _e = class extends U {
	constructor(e, t, n, r, i) {
		super(e, t, n, r, i), this.type = 5;
	}
	_$AI(e, t = this) {
		if ((e = V(this, e, t, 0) ?? R) === L) return;
		let n = this._$AH, r = e === R && n !== R || e.capture !== n.capture || e.once !== n.once || e.passive !== n.passive, i = e !== R && (n === R || r);
		r && this.element.removeEventListener(this.name, this, n), i && this.element.addEventListener(this.name, this, e), this._$AH = e;
	}
	handleEvent(e) {
		typeof this._$AH == "function" ? this._$AH.call(this.options?.host ?? this.element, e) : this._$AH.handleEvent(e);
	}
}, ve = class {
	constructor(e, t, n) {
		this.element = e, this.type = 6, this._$AN = void 0, this._$AM = t, this.options = n;
	}
	get _$AU() {
		return this._$AM._$AU;
	}
	_$AI(e) {
		V(this, e);
	}
}, ye = b.litHtmlPolyfillSupport;
ye?.(B, H), (b.litHtmlVersions ??= []).push("3.3.3");
var be = (e, t, n) => {
	let r = n?.renderBefore ?? t, i = r._$litPart$;
	if (i === void 0) {
		let e = n?.renderBefore ?? null;
		r._$litPart$ = i = new H(t.insertBefore(E(), e), e, void 0, n ?? {});
	}
	return i._$AI(e), i;
}, W = globalThis, G = class extends y {
	constructor() {
		super(...arguments), this.renderOptions = { host: this }, this._$Do = void 0;
	}
	createRenderRoot() {
		let e = super.createRenderRoot();
		return this.renderOptions.renderBefore ??= e.firstChild, e;
	}
	update(e) {
		let t = this.render();
		this.hasUpdated || (this.renderOptions.isConnected = this.isConnected), super.update(e), this._$Do = be(t, this.renderRoot, this.renderOptions);
	}
	connectedCallback() {
		super.connectedCallback(), this._$Do?.setConnected(!0);
	}
	disconnectedCallback() {
		super.disconnectedCallback(), this._$Do?.setConnected(!1);
	}
	render() {
		return L;
	}
};
G._$litElement$ = !0, G.finalized = !0, W.litElementHydrateSupport?.({ LitElement: G });
var xe = W.litElementPolyfillSupport;
xe?.({ LitElement: G }), (W.litElementVersions ??= []).push("4.2.2");
//#endregion
//#region src/features/widgets/embed/src/runtime/runtimeConfig.js
function Se(e) {
	return e?.trim() ? e.replace(/\/+$/, "") : "/api/widgets";
}
function Ce() {
	return globalThis.window?.AnomalyIQWidgets;
}
function we(e = {}) {
	globalThis.window && (globalThis.window.AnomalyIQWidgets = {
		...globalThis.window.AnomalyIQWidgets,
		...e,
		defaults: {
			...globalThis.window.AnomalyIQWidgets?.defaults,
			...e.defaults
		}
	}, globalThis.window.dispatchEvent(new CustomEvent("anomaly-widgets-configured")));
}
function Te(e) {
	return Se(e?.endpoint || Ce()?.endpoint);
}
function Ee(e) {
	if (!(!e || !globalThis.window)) return e.split(".").reduce((e, t) => e?.[t], globalThis.window);
}
async function De(e) {
	let t = e?.token || e?.getAttribute?.("token");
	if (t) return t;
	let n = e?.tokenProvider || e?.getAttribute?.("token-provider"), r = typeof n == "function" ? n : Ee(n);
	if (typeof r == "function") return r(e);
	let i = Ce();
	return typeof i?.tokenProvider == "function" ? i.tokenProvider(e) : i?.token ?? "";
}
//#endregion
//#region src/features/widgets/embed/src/shared/apiFetch.js
async function Oe(e, t, n = {}) {
	if (!e.token) throw Error("Missing ERP-signed widget JWT.");
	let r = await fetch(`${Te(e)}${t}`, {
		...n,
		headers: {
			"Content-Type": "application/json",
			Authorization: `Bearer ${e.token}`,
			...n.headers
		}
	});
	if (!r.ok) {
		let e = `HTTP ${r.status}`;
		try {
			let t = await r.json();
			e = t?.message || t?.error || e;
		} catch {}
		throw Error(e);
	}
	return r.status === 204 ? null : r.json();
}
//#endregion
//#region src/features/widgets/embed/src/core/widgetStyles.js
var ke = o`
  :host {
    color: var(--anomaly-text-primary, #16181b);
    display: block;
    font-family: var(--anomaly-font-family, "DM Sans", system-ui, sans-serif);
    min-width: 0;
    --widget-border: var(--anomaly-border-color, #dde1e4);
    --widget-bg: var(--anomaly-surface, #fff);
    --widget-canvas: var(--anomaly-background, #f7f8f9);
    --widget-muted: var(--anomaly-text-muted, #8b9096);
    --widget-soft: var(--anomaly-text-secondary, #5b6169);
    --widget-radius: var(--anomaly-border-radius, 14px);
    --widget-accent: var(--anomaly-accent-color, #2b6e63);
    --widget-primary: var(--anomaly-primary-color, #d94f3d);
  }

  * { box-sizing: border-box; }

  .card {
    background: var(--widget-bg);
    border: 1px solid var(--widget-border);
    border-radius: var(--widget-radius);
    box-shadow: 0 8px 24px rgba(22, 24, 27, 0.08), 0 2px 6px rgba(22, 24, 27, 0.04);
    color: var(--anomaly-text-primary, #16181b);
    max-width: min(100%, 620px);
    overflow: hidden;
    width: 100%;
  }

  .badge-strip {
    align-items: center;
    background: color-mix(in srgb, var(--widget-primary) 10%, transparent);
    border-bottom: 1px dashed color-mix(in srgb, var(--widget-primary) 35%, transparent);
    color: var(--widget-primary);
    display: flex;
    font-size: 11px;
    font-weight: 800;
    gap: 8px;
    padding: 8px 14px;
  }

  .live-dot {
    background: #2f9e5b;
    border-radius: 50%;
    box-shadow: 0 0 0 0 rgba(47, 158, 91, 0.45);
    height: 7px;
    width: 7px;
  }

  header {
    align-items: center;
    background: var(--widget-bg);
    border-bottom: 1px solid var(--widget-border);
    color: inherit;
    display: flex;
    gap: 12px;
    justify-content: space-between;
    padding: 14px;
  }

  .title-block {
    align-items: center;
    display: flex;
    gap: 10px;
    min-width: 0;
  }

  .logo-mark {
    align-items: center;
    background: var(--widget-primary);
    border-radius: 7px;
    color: #fff;
    display: flex;
    flex: 0 0 24px;
    font-size: 10px;
    font-weight: 900;
    height: 24px;
    justify-content: center;
    letter-spacing: -0.04em;
    width: 24px;
  }

  h3, p { margin: 0; }
  h3 { font-size: 13.5px; font-weight: 900; letter-spacing: -0.01em; }
  header p { color: var(--widget-muted); font-size: 11px; font-weight: 700; margin-top: 2px; }

  .body {
    background: var(--widget-bg);
    display: grid;
    gap: 10px;
    padding: 14px;
  }

  .muted,
  .message,
  .meta {
    color: var(--widget-muted);
    font-size: 12px;
  }

  .message {
    background: var(--widget-canvas);
    border: 1px dashed color-mix(in srgb, var(--widget-primary) 35%, transparent);
    border-radius: calc(var(--widget-radius) * 0.72);
    color: var(--widget-soft);
    line-height: 1.45;
    padding: 16px;
    text-align: center;
  }

  .error {
    background: color-mix(in srgb, var(--anomaly-danger, #dc2626) 8%, #fff);
    border-color: color-mix(in srgb, var(--anomaly-danger, #dc2626) 35%, transparent);
    color: var(--anomaly-danger, #dc2626);
  }

  .preview-summary {
    color: var(--widget-soft);
    font-size: 12px;
    font-weight: 700;
    line-height: 1.45;
  }

  .row {
    align-items: center;
    background: color-mix(in srgb, var(--anomaly-text-primary, #16181b) 3.5%, transparent);
    border: 1px solid transparent;
    border-radius: calc(var(--widget-radius) * 0.58);
    display: flex;
    gap: 10px;
    justify-content: space-between;
    min-width: 0;
    padding: 10px;
  }

  .row:hover {
    border-color: var(--widget-border);
    background: var(--widget-canvas);
  }

  .row-dot {
    background: var(--widget-accent);
    border-radius: 50%;
    flex: 0 0 8px;
    height: 8px;
    width: 8px;
  }

  .row-dot.critical { background: var(--widget-primary); }
  .row-dot.warning { background: var(--anomaly-warning, #d97706); }
  .row-dot.info { background: var(--widget-accent); }

  .main { flex: 1; min-width: 0; }
  .title { font-size: 12.8px; font-weight: 850; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .metric { color: var(--widget-primary); flex-shrink: 0; font-family: var(--anomaly-font-mono, monospace); font-size: 12px; font-weight: 900; white-space: nowrap; }

  .kpis {
    display: grid;
    gap: 8px;
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .kpi {
    background: var(--widget-canvas);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.72);
    padding: 10px;
  }

  .kpi strong {
    color: var(--anomaly-text-primary, #16181b);
    display: block;
    font-size: 19px;
    font-weight: 950;
    line-height: 1;
  }

  .kpi span {
    color: var(--widget-muted);
    display: block;
    font-size: 10px;
    font-weight: 850;
    letter-spacing: 0.06em;
    margin-top: 5px;
    text-transform: uppercase;
  }

  input,
  select {
    background: var(--widget-bg);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.58);
    color: inherit;
    font: inherit;
    outline: none;
    padding: 9px 10px;
    width: 100%;
  }

  input:focus,
  select:focus {
    border-color: var(--widget-primary);
    box-shadow: 0 0 0 3px color-mix(in srgb, var(--widget-primary) 16%, transparent);
  }

  button {
    align-items: center;
    background: var(--widget-bg);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.64);
    color: var(--widget-soft);
    cursor: pointer;
    display: inline-flex;
    font: inherit;
    font-size: 12px;
    font-weight: 850;
    justify-content: center;
    padding: 9px 12px;
    transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease, transform 0.1s ease;
  }

  button:hover:not(:disabled) {
    border-color: var(--anomaly-text-primary, #16181b);
    color: var(--anomaly-text-primary, #16181b);
  }

  button:disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }

  .primary-action {
    background: var(--widget-primary);
    border-color: var(--widget-primary);
    box-shadow: 0 4px 10px color-mix(in srgb, var(--widget-primary) 26%, transparent);
    color: #fff;
  }

  .primary-action:hover:not(:disabled) {
    color: #fff;
    transform: translateY(-1px);
  }

  .segmented {
    background: var(--widget-canvas);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.66);
    display: flex;
    gap: 3px;
    padding: 3px;
  }

  .segmented button {
    background: transparent;
    border: none;
    flex: 1;
  }

  .segmented button.active {
    background: var(--widget-bg);
    box-shadow: 0 1px 2px rgba(22, 24, 27, 0.05);
    color: var(--anomaly-text-primary, #16181b);
  }

  .grid { display: grid; gap: 10px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .full { grid-column: 1 / -1; }

  .result {
    align-items: center;
    background: var(--widget-canvas);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.78);
    display: flex;
    gap: 12px;
    padding: 12px;
  }

  .gauge {
    align-items: center;
    border-radius: 999px;
    color: #fff;
    display: flex;
    flex: 0 0 74px;
    font-size: 22px;
    font-weight: 950;
    height: 74px;
    justify-content: center;
  }

  .mini-bars {
    align-items: end;
    display: flex;
    gap: 6px;
    height: 58px;
    padding: 0 2px;
  }

  .mini-bars span {
    background: color-mix(in srgb, var(--anomaly-text-primary, #16181b) 12%, transparent);
    border-radius: 4px 4px 0 0;
    flex: 1;
  }

  .mini-bars span:nth-child(4),
  .mini-bars span:nth-child(7) {
    background: var(--widget-accent);
  }

  @media (max-width: 560px) {
    header { align-items: flex-start; }
    .kpis,
    .grid { grid-template-columns: 1fr; }
    .row { align-items: flex-start; flex-direction: column; }
    .metric { white-space: normal; }
  }
`, K = class extends G {
	static properties = {
		token: { type: String },
		tokenProvider: { attribute: "token-provider" },
		endpoint: { type: String },
		preview: {
			type: Boolean,
			reflect: !0
		},
		companyName: {
			type: String,
			attribute: "company-name"
		},
		loading: { state: !0 },
		error: { state: !0 }
	};
	static styles = ke;
	constructor(e) {
		super(), this.title = e, this.token = "", this.tokenProvider = "", this.endpoint = "", this.preview = !1, this.companyName = "AnomalyIQ", this.loading = !1, this.error = "";
	}
	connectedCallback() {
		super.connectedCallback(), this.handleRuntimeConfig = () => this.load(), globalThis.addEventListener("anomaly-widgets-configured", this.handleRuntimeConfig), this.load();
	}
	disconnectedCallback() {
		globalThis.removeEventListener("anomaly-widgets-configured", this.handleRuntimeConfig), super.disconnectedCallback();
	}
	async resolveToken() {
		return this.token = await De(this), this.token;
	}
	apiFetch(e, t) {
		return Oe(this, e, t);
	}
	async load() {
		this.preview || (await this.resolveToken(), await this.loadData());
	}
	renderShell(e) {
		let t = this.error ? F`<div class="message error">${this.error}</div>` : R, n = this.loading ? F`<div class="message">Loading...</div>` : R, r = !this.error && !this.loading ? e : R;
		return F`
      <article class="card">
        <div class="badge-strip"><span class="live-dot"></span> Widget ERP sécurisé</div>
        <header>
          <div class="title-block">
            <span class="logo-mark">AI</span>
            <div>
              <h3>${this.title}</h3>
              <p>${this.companyName}</p>
            </div>
          </div>
          <slot name="header-action"></slot>
        </header>
        <div class="body">
          ${t}
          ${n}
          ${r}
        </div>
      </article>
    `;
	}
	renderPreview(e = "Preview only. Real ERP data loads with an ERP-signed JWT.") {
		let t = typeof e == "string" ? F`<div class="message">${e}</div>` : e;
		return this.renderShell(t);
	}
};
//#endregion
//#region src/features/widgets/embed/src/shared/adapters.js
function q(e, t = "") {
	for (let t of e) if (t != null && t !== "") return t;
	return t;
}
function J(e, t = (e) => e) {
	let n = [];
	Array.isArray(e) ? n = e : Array.isArray(e?.items) ? n = e.items : Array.isArray(e?.content) && (n = e.content);
	let r = n.map(t);
	return {
		items: r,
		total: Number(q([e?.total, e?.totalElements], r.length)),
		page: Number(q([e?.page, e?.number], 0)),
		size: Number(q([e?.size], r.length)),
		totalPages: Number(q([e?.totalPages], 1))
	};
}
function Ae(e = {}) {
	let t = q([e.amount, e.actualAmount], null), n = q([
		e.series,
		e.seriesName,
		e.seriesGroupLabel,
		e.seriesGroupKey
	], "");
	return {
		...e,
		amount: t,
		series: n,
		id: q([e.id], ""),
		type: q([e.type, e.anomalyType], "UNKNOWN"),
		date: q([
			e.date,
			e.detectionDate,
			e.expectedDate
		], ""),
		label: q([
			e.label,
			e.seriesName,
			e.seriesGroupLabel,
			e.seriesGroupKey,
			e.supplier
		], "Alert"),
		score: q([e.score], 0),
		status: q([e.status], "PENDING")
	};
}
function je(e = {}) {
	let t = typeof e.detectedAt == "string" ? e.detectedAt.slice(0, 10) : null, n = q([
		e.series,
		e.seriesName,
		e.seriesGroupLabel,
		e.seriesGroupKey,
		e.documentGroupKey
	], "");
	return {
		...e,
		series: n,
		id: q([e.id], ""),
		type: q([e.type, e.anomalyType], "UNKNOWN"),
		date: q([
			e.date,
			e.documentDate,
			t
		], ""),
		amount: q([e.amount, e.documentAmount], null),
		label: q([
			e.label,
			e.seriesName,
			e.seriesGroupLabel,
			e.supplier,
			n
		], "Anomaly"),
		score: q([e.score], 0),
		severity: q([e.severity], "NORMAL")
	};
}
function Me(e = {}) {
	return {
		...e,
		anomalyType: q([e.anomalyType, e.anomaly_type], null),
		referenceMu: q([e.referenceMu, e.reference_mu], null),
		maxAcceptable: q([e.maxAcceptable, e.max_acceptable], null)
	};
}
//#endregion
//#region src/features/widgets/embed/src/shared/formatters.js
function Y(e) {
	return e == null || e === "" ? "-" : new Intl.NumberFormat("fr-FR", {
		style: "currency",
		currency: "EUR",
		maximumFractionDigits: 0
	}).format(Number(e));
}
function Ne(e) {
	return e === "CRITIQUE" ? "var(--anomaly-danger, #dc2626)" : e === "ALERTE" ? "var(--anomaly-warning, #d97706)" : "var(--anomaly-success, #16a34a)";
}
function Pe(e) {
	return {
		PENDING: "Pending",
		CONFIRMED: "Confirmed",
		REJECTED: "Rejected",
		IGNORED: "Ignored"
	}[e] ?? e;
}
//#endregion
//#region src/features/widgets/embed/src/elements/AlertsWidget.js
var Fe = [
	{
		label: "Facture INV-2048 · Nord IT Services",
		type: "Montant",
		date: "2024-06-14",
		status: "PENDING",
		amount: 18240,
		score: 88
	},
	{
		label: "Facture INV-2039 · Est Tech Solutions",
		type: "Montant",
		date: "2024-06-12",
		status: "PENDING",
		amount: 9450,
		score: 73
	},
	{
		label: "Facture INV-2027 · Sud-Ouest Logistique",
		type: "Rythme",
		date: "2024-06-09",
		status: "CONFIRMED",
		amount: 3100,
		score: 61
	}
], Ie = class extends K {
	static properties = {
		...K.properties,
		statusFilter: {
			type: String,
			attribute: "status-filter"
		},
		refreshKey: {
			type: Number,
			attribute: "refresh-key"
		},
		page: { state: !0 },
		loadingMore: { state: !0 }
	};
	constructor() {
		super("AnomalyIQ alerts"), this.statusFilter = "PENDING", this.refreshKey = 0, this.page = null, this.pageNum = 0, this.loadingMore = !1;
	}
	updated(e) {
		(e.has("statusFilter") || e.has("refreshKey")) && this.load();
	}
	async loadData() {
		if (this.preview) return;
		if (!this.token) {
			this.error = "Missing ERP-signed widget JWT.";
			return;
		}
		this.loading = !0, this.error = "", this.pageNum = 0;
		let e = new URLSearchParams({
			page: "0",
			size: "25"
		});
		this.statusFilter && e.set("status", this.statusFilter);
		try {
			this.page = J(await this.apiFetch(`/alerts?${e}`), Ae);
		} catch (e) {
			this.error = e instanceof Error ? e.message : "Unable to load alerts.";
		} finally {
			this.loading = !1;
		}
	}
	async loadMore() {
		let e = this.page?.total ?? 0, t = this.page?.items?.length ?? 0;
		if (!(this.loadingMore || t >= e)) {
			this.loadingMore = !0;
			try {
				let t = this.pageNum + 1, n = new URLSearchParams({
					page: String(t),
					size: "25"
				});
				this.statusFilter && n.set("status", this.statusFilter);
				let r = J(await this.apiFetch(`/alerts?${n}`), Ae);
				this.pageNum = t, this.page = {
					...r,
					items: [...this.page?.items ?? [], ...r.items],
					total: r.total ?? e
				};
			} catch {} finally {
				this.loadingMore = !1;
			}
		}
	}
	render() {
		let e = this.preview ? Fe : this.page?.items ?? [], t = e.length === 0 ? F`<div class="message">No alerts.</div>` : R, n = e.map((e) => F`
      <div class="row">
        <span class="row-dot ${Number(e.score) >= 80 ? "critical" : "warning"}"></span>
        <div class="main">
          <div class="title">${e.label}</div>
          <div class="meta">${e.type} · ${e.date || "-"} · ${Pe(e.status)}</div>
        </div>
        <div class="metric">${Y(e.amount)} · ${Math.round(Number(e.score) || 0)}</div>
      </div>
    `), r = this.preview ? e.length : this.page?.total ?? e.length, i = !this.preview && e.length && e.length < r ? F`<button class="load-more" type="button" ?disabled=${this.loadingMore} @click=${() => this.loadMore()}
          style="width:100%;margin-top:8px;padding:9px;border-radius:10px;border:1px solid var(--widget-border);background:var(--widget-bg);color:var(--widget-soft);font:inherit;font-size:11.5px;font-weight:700;cursor:pointer;">
          ${this.loadingMore ? "Chargement…" : `Charger plus (${r - e.length} restantes)`}</button>` : R;
		return this.renderShell(F`
      ${t}
      ${n}
      ${i}
    `);
	}
}, Le = {
	CONFIRMED: "Anomalie confirmée. Le seuil IA sera renforcé pour ce groupe.",
	REJECTED: "Marquée comme faux positif. Le seuil IA sera ajusté pour ce groupe."
}, Re = [
	{
		id: "p1",
		label: "centre=CC-NORD · article=IT-SERVICES",
		type: "AMOUNT",
		date: "2024-06-14",
		amount: 18240,
		score: 100,
		severity: "ALERTE",
		status: "PENDING",
		recordType: "INVOICE",
		referenceMu: 8200,
		maxAcceptable: 9020,
		explanation: "Le montant dépasse d'environ 22 % la moyenne apprise pour cette série."
	},
	{
		id: "p2",
		label: "centre=CC-EST · article=IT-SERVICES",
		type: "AMOUNT",
		date: "2024-06-12",
		amount: 9450,
		score: 88,
		severity: "ALERTE",
		status: "PENDING",
		recordType: "INVOICE",
		referenceMu: 7600,
		maxAcceptable: 8360,
		explanation: "Écart modéré au-dessus de la bande de tolérance."
	},
	{
		id: "p3",
		label: "centre=CC-SUD · article=LOGISTIQUE",
		type: "RHYTHM_EXTRA",
		date: "2024-06-09",
		amount: 3100,
		score: 61,
		severity: "OK",
		status: "CONFIRMED",
		recordType: "INVOICE",
		referenceMu: 3e3,
		maxAcceptable: 3300,
		explanation: "Cadence de facturation inhabituelle sur la série."
	}
], ze = {
	median: 1643,
	low: 380,
	high: 3200,
	points: [
		3200,
		1650,
		1420,
		2200,
		1200,
		800,
		1100,
		2600,
		1900,
		3600,
		2400,
		1360,
		1120,
		1700,
		2100,
		3300,
		5200,
		1600,
		2e3,
		1170,
		900,
		700,
		1620,
		1230,
		18240,
		1500,
		1900,
		700,
		500,
		9200
	].map((e) => ({
		amount: e,
		isAnomaly: e > 5e3
	}))
};
function X(e) {
	let t = Number(e) || 0;
	return Math.round(t > 1 ? t : t * 100);
}
function Be(e) {
	return {
		AMOUNT: "Montant",
		MISSING: "Manquant",
		RHYTHM_EXTRA: "Rythme inattendu"
	}[e] ?? e ?? "Anomalie";
}
function Ve(e) {
	if (!e) return "-";
	let t = new Date(e);
	return Number.isNaN(t.getTime()) ? String(e) : t.toLocaleDateString("fr-FR");
}
var He = class extends K {
	static styles = [K.styles, o`
    :host {
      container-type: inline-size;
      min-width: 0;
      /* Design palette — the accent (red) follows the connector theme; the rest are neutral. */
      --w-card: var(--widget-bg, #ffffff);
      --w-border: var(--widget-border, #EAEBF3);
      --w-text: var(--anomaly-text-primary, #1C1F35);
      --w-text2: var(--widget-soft, #8B8FA6);
      --w-muted: var(--widget-muted, #B7BACD);
      --w-red: var(--widget-primary, #EF5468);
      --w-red-bg: color-mix(in srgb, var(--w-red) 12%, transparent);
      --w-red-bg-strong: color-mix(in srgb, var(--w-red) 20%, transparent);
      --w-green: var(--anomaly-success, #17A673);
      --w-green-bg: color-mix(in srgb, var(--w-green) 12%, transparent);
      --w-orange: var(--anomaly-accent, #F5A623);
      --w-blue: #4C6EF5;
      --w-panel-bg: color-mix(in srgb, var(--w-border) 34%, var(--w-card));
      --w-rlg: var(--widget-radius, 18px);
      --w-rmd: calc(var(--widget-radius, 18px) * 0.66);
      --w-rsm: 8px;
    }

    /* The anomalies widget is a full dashboard (list + detail), so it overrides the base
       620px cap and fills the width its host gives it. */
    .card { max-width: 100%; }
    .body { padding: 14px; }

    .app {
      display: grid;
      grid-template-columns: minmax(300px, 0.9fr) minmax(0, 1.35fr);
      gap: 16px;
      align-items: start;
      min-width: 0;
    }

    /* ---------- LIST ---------- */
    .list-panel {
      background: var(--w-card);
      border: 1px solid var(--w-border);
      border-radius: var(--w-rlg);
      display: flex;
      flex-direction: column;
      overflow: hidden;
      min-width: 0;
    }
    .list-header {
      display: flex; align-items: center; justify-content: space-between;
      padding: 16px 16px 12px;
    }
    .list-header-title {
      display: flex; align-items: center; gap: 8px;
      font-size: 12.5px; font-weight: 800; letter-spacing: .04em; color: var(--w-text);
    }
    .list-header-title .warn { color: var(--w-red); font-size: 14px; }
    .count-badge {
      background: var(--w-red-bg); color: var(--w-red);
      font-weight: 800; font-size: 11.5px; padding: 2px 8px; border-radius: 999px;
    }
    .csv-btn {
      display: inline-flex; align-items: center; gap: 6px;
      font: inherit; font-size: 11.5px; font-weight: 700; color: var(--w-text2);
      background: var(--w-panel-bg); border: 1px solid var(--w-border);
      border-radius: var(--w-rsm); padding: 6px 10px; cursor: pointer;
    }
    .csv-btn:hover:not(:disabled) { color: var(--w-text); border-color: var(--w-muted); }
    .csv-btn:disabled { opacity: .5; cursor: default; }

    .list-scroll {
      max-height: 560px; overflow-y: auto;
      padding: 0 10px 10px; display: flex; flex-direction: column; gap: 8px;
    }
    .list-scroll::-webkit-scrollbar { width: 6px; }
    .list-scroll::-webkit-scrollbar-thumb { background: var(--w-border); border-radius: 10px; }

    .anomaly-card {
      display: flex; align-items: center; gap: 12px;
      padding: 11px 12px; border-radius: var(--w-rmd);
      border: 1px solid transparent; background: var(--w-card);
      cursor: pointer; text-align: left; font: inherit; color: inherit; width: 100%;
      transition: background .12s ease, border-color .12s ease;
    }
    .anomaly-card:hover { background: var(--w-panel-bg); }
    .anomaly-card.active { border-color: var(--w-red); background: var(--w-red-bg); }

    .anomaly-icon {
      flex: 0 0 auto; width: 30px; height: 30px; border-radius: 9px;
      display: flex; align-items: center; justify-content: center;
      background: var(--w-red-bg-strong); color: var(--w-red); font-size: 13px;
    }
    .anomaly-main { flex: 1 1 auto; min-width: 0; }
    .anomaly-title {
      font-size: 12.5px; font-weight: 700; color: var(--w-text);
      white-space: nowrap; overflow: hidden; text-overflow: ellipsis; margin-bottom: 6px;
    }
    .anomaly-meta { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
    .tag { font-size: 9px; font-weight: 800; letter-spacing: .03em; padding: 2px 6px; border-radius: 5px; text-transform: uppercase; }
    .tag-facture { background: var(--w-red-bg-strong); color: var(--w-red); }
    .tag-montant { background: var(--w-panel-bg); color: var(--w-text2); }
    .anomaly-amount { font-size: 11.5px; font-weight: 700; color: var(--w-text); }
    .anomaly-date { font-size: 11px; color: var(--w-muted); }

    .anomaly-score { flex: 0 0 auto; text-align: center; background: var(--w-red-bg-strong); border-radius: 10px; padding: 5px 9px; }
    .anomaly-score .val { font-size: 12.5px; font-weight: 900; color: var(--w-red); line-height: 1.1; }
    .anomaly-score .lbl { font-size: 7.5px; font-weight: 800; letter-spacing: .05em; color: var(--w-red); opacity: .75; }
    .chevron { color: var(--w-muted); font-size: 16px; flex: 0 0 auto; }

    /* ---------- DETAIL ---------- */
    .detail-panel { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
    .d-card { background: var(--w-card); border: 1px solid var(--w-border); border-radius: var(--w-rlg); }
    .group-card { padding: 20px; }
    .group-header {
      display: flex; align-items: flex-start; justify-content: space-between; gap: 14px;
      padding-bottom: 14px; border-bottom: 1px solid var(--w-border); margin-bottom: 14px;
    }
    .eyebrow { font-size: 10px; font-weight: 800; letter-spacing: .07em; color: var(--w-text2); text-transform: uppercase; }
    .group-title {
      font-size: 15px; font-weight: 800; margin: 4px 0 0; color: var(--w-text);
      overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
    }
    .close-btn {
      width: 28px; height: 28px; border-radius: 8px; border: 1px solid var(--w-border);
      background: var(--w-card); color: var(--w-text2); font: inherit; font-size: 13px; cursor: pointer; flex: 0 0 auto;
    }
    .close-btn:hover { background: var(--w-panel-bg); color: var(--w-text); }

    .group-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 16px 14px; }
    .stat-label { font-size: 9.5px; font-weight: 800; letter-spacing: .05em; color: var(--w-text2); text-transform: uppercase; margin-bottom: 5px; }
    .stat-value { font-size: 14px; font-weight: 800; color: var(--w-text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .stat-value.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 11px; }
    .stat-value.red { color: var(--w-red); }
    .stat-value.blue { color: var(--w-blue); }

    .chart-card { padding: 20px; min-width: 0; }
    .chart-title {
      display: flex; align-items: center; gap: 7px; font-size: 11px; font-weight: 800;
      color: var(--w-text2); letter-spacing: .03em; text-transform: uppercase; margin-bottom: 12px;
    }
    .chart-title .ic { color: var(--w-blue); font-size: 13px; }
    .chart-wrap { width: 100%; overflow-x: auto; }
    .chart-wrap svg { display: block; }
    .legend { display: flex; gap: 16px; margin-top: 10px; flex-wrap: wrap; }
    .legend-item { display: flex; align-items: center; gap: 6px; font-size: 10.5px; color: var(--w-text2); }
    .legend-swatch { width: 14px; height: 0; border-top: 2px dashed; }

    .decision-card { padding: 18px 20px; }
    .decision-top { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
    .decision-title { font-size: 12px; font-weight: 800; color: var(--w-text); }
    .decision-sub { font-size: 11px; color: var(--w-text2); margin-top: 2px; }
    .decision-buttons { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .decision-btn {
      display: flex; align-items: center; gap: 12px; padding: 13px 14px; border-radius: var(--w-rmd);
      border: 1.5px solid transparent; cursor: pointer; text-align: left; font: inherit;
      transition: transform .08s ease, box-shadow .12s ease;
    }
    .decision-btn:active:not(:disabled) { transform: scale(.98); }
    .decision-btn:disabled { opacity: .55; cursor: default; }
    .decision-btn.confirm { background: var(--w-red-bg); border-color: color-mix(in srgb, var(--w-red) 40%, transparent); }
    .decision-btn.reject { background: var(--w-green-bg); border-color: color-mix(in srgb, var(--w-green) 40%, transparent); }
    .decision-btn.confirm.selected { border-color: var(--w-red); border-width: 2px; }
    .decision-btn.reject.selected { border-color: var(--w-green); border-width: 2px; }
    .decision-btn .ico { width: 30px; height: 30px; border-radius: 9px; display: flex; align-items: center; justify-content: center; font-size: 14px; flex: 0 0 auto; background: var(--w-card); }
    .decision-btn.confirm .ico { color: var(--w-red); }
    .decision-btn.reject .ico { color: var(--w-green); }
    .decision-btn .label { font-size: 13px; font-weight: 800; }
    .decision-btn.confirm .label { color: var(--w-red); }
    .decision-btn.reject .label { color: var(--w-green); }
    .decision-btn .sub { font-size: 11px; color: var(--w-text2); margin-top: 1px; }

    .status-banner { margin-top: 12px; font-size: 12px; font-weight: 700; padding: 9px 12px; border-radius: var(--w-rsm); }
    .status-banner.confirm { background: var(--w-red-bg); color: var(--w-red); }
    .status-banner.reject { background: var(--w-green-bg); color: var(--w-green); }
    .status-banner.error { background: var(--w-red-bg); color: var(--w-red); }

    .empty-state { padding: 44px 24px; text-align: center; color: var(--w-text2); font-size: 12.5px; }

    .load-more {
      margin: 4px 2px 2px; padding: 9px; border-radius: var(--w-rmd);
      border: 1px solid var(--w-border); background: var(--w-panel-bg);
      color: var(--w-text2); font: inherit; font-size: 11.5px; font-weight: 700; cursor: pointer;
    }
    .load-more:hover:not(:disabled) { color: var(--w-text); border-color: var(--w-muted); }
    .load-more:disabled { opacity: .6; cursor: default; }

    @container (max-width: 780px) {
      .app { grid-template-columns: 1fr; }
      .group-grid { grid-template-columns: 1fr 1fr; }
      .decision-buttons { grid-template-columns: 1fr; }
    }
    @media (max-width: 760px) {
      .app { grid-template-columns: 1fr; }
      .group-grid { grid-template-columns: 1fr 1fr; }
      .decision-buttons { grid-template-columns: 1fr; }
    }
  `];
	static properties = {
		...K.properties,
		refreshKey: {
			type: Number,
			attribute: "refresh-key"
		},
		aggregate: { state: !0 },
		page: { state: !0 },
		selectedId: { state: !0 },
		distribution: { state: !0 },
		distributionLoading: { state: !0 },
		feedbackState: { state: !0 },
		loadingMore: { state: !0 }
	};
	constructor() {
		super("AnomalyIQ anomalies"), this.refreshKey = 0, this.aggregate = null, this.page = null, this.selectedId = "", this.distribution = null, this.distributionLoading = !1, this.feedbackState = {
			id: "",
			status: "",
			message: "",
			decision: ""
		}, this.pageNum = 0, this.loadingMore = !1;
	}
	updated(e) {
		e.has("refreshKey") && this.load();
	}
	async loadData() {
		if (!this.preview) {
			if (!this.token) {
				this.error = "Missing ERP-signed widget JWT.";
				return;
			}
			this.loading = !0, this.error = "";
			try {
				this.pageNum = 0;
				let e = J(await this.apiFetch("/anomalies?page=0&size=50"), je), t = e.items, n = t.some((e) => e.id === this.selectedId) ? this.selectedId : t[0]?.id ?? "";
				this.page = e, this.aggregate = null, this.selectedId = n, this.feedbackState = {
					id: "",
					status: "",
					message: "",
					decision: ""
				}, this.loadAggregate(), n ? this.loadDistribution(n) : this.distribution = null;
			} catch (e) {
				this.error = e instanceof Error ? e.message : "Unable to load anomalies.";
			} finally {
				this.loading = !1;
			}
		}
	}
	async loadAggregate() {
		try {
			this.aggregate = await this.apiFetch("/anomalies/aggregate");
		} catch {
			this.aggregate = null;
		}
	}
	async loadMore() {
		let e = this.page?.total ?? 0, t = this.page?.items?.length ?? 0;
		if (!(this.loadingMore || t >= e)) {
			this.loadingMore = !0;
			try {
				let t = this.pageNum + 1, n = J(await this.apiFetch(`/anomalies?page=${t}&size=50`), je);
				this.pageNum = t, this.page = {
					...n,
					items: [...this.page?.items ?? [], ...n.items],
					total: n.total ?? e
				};
			} catch {} finally {
				this.loadingMore = !1;
			}
		}
	}
	selectedAnomaly() {
		let e = this.page?.items ?? [];
		return e.find((e) => e.id === this.selectedId) ?? e[0] ?? null;
	}
	async selectAnomaly(e) {
		if (this.preview) {
			this.selectedId = e?.id ?? this.selectedId;
			return;
		}
		!e?.id || e.id === this.selectedId || (this.selectedId = e.id, this.feedbackState = {
			id: "",
			status: "",
			message: "",
			decision: ""
		}, await this.loadDistribution(e.id));
	}
	deselect() {
		this.preview || (this.selectedId = "", this.distribution = null);
	}
	async loadDistribution(e) {
		if (e) {
			this.distributionLoading = !0;
			try {
				this.distribution = await this.apiFetch(`/anomalies/${e}/distribution`);
			} catch {
				this.distribution = null;
			} finally {
				this.distributionLoading = !1;
			}
		}
	}
	async sendFeedback(e) {
		let t = this.selectedAnomaly();
		if (!(!t?.id || this.feedbackState.status === "loading")) {
			this.feedbackState = {
				id: t.id,
				status: "loading",
				message: "Enregistrement…",
				decision: e
			};
			try {
				await this.apiFetch(`/anomalies/${t.id}/feedback`, {
					method: "POST",
					body: JSON.stringify({
						decision: e,
						comment: "Widget decision"
					})
				}), this.feedbackState = {
					id: t.id,
					status: "success",
					message: Le[e] ?? "Décision enregistrée.",
					decision: e
				}, this.page = {
					...this.page,
					items: (this.page?.items ?? []).map((e) => e.id === t.id ? {
						...e,
						status: "TREATED"
					} : e)
				};
			} catch (n) {
				this.feedbackState = {
					id: t.id,
					status: "error",
					message: n instanceof Error ? n.message : "Échec de l'enregistrement.",
					decision: e
				};
			}
		}
	}
	exportCsv(e) {
		let t = [
			"id",
			"libelle",
			"type",
			"montant",
			"date",
			"score",
			"statut"
		], n = (e) => `"${String(e ?? "").replace(/"/g, "\"\"")}"`, r = [t, ...e.map((e) => [
			e.id,
			e.label,
			Be(e.type),
			e.amount,
			e.date,
			X(e.score),
			e.status
		])].map((e) => e.map(n).join(";")).join("\n"), i = URL.createObjectURL(new Blob([r], { type: "text/csv;charset=utf-8;" })), a = document.createElement("a");
		a.href = i, a.download = "anomalies.csv", a.click(), URL.revokeObjectURL(i);
	}
	renderRows(e, t) {
		return e.map((e) => F`
      <button class="anomaly-card ${e.id === t ? "active" : ""}" type="button" @click=${() => this.selectAnomaly(e)}>
        <span class="anomaly-icon">&#9888;</span>
        <span class="anomaly-main">
          <span class="anomaly-title">${e.label}</span>
          <span class="anomaly-meta">
            <span class="tag tag-facture">${e.recordType || "FACTURE"}</span>
            <span class="tag tag-montant">${Be(e.type)}</span>
            <span class="anomaly-amount">${Y(e.amount)}</span>
            <span class="anomaly-date">${Ve(e.date)}</span>
          </span>
        </span>
        <span class="anomaly-score"><span class="val">${X(e.score)}%</span><span class="lbl">SCORE</span></span>
        <span class="chevron">&#8250;</span>
      </button>
    `);
	}
	renderChart(e, t) {
		if (this.distributionLoading) return F`<div class="empty-state">Chargement de la distribution…</div>`;
		let n = (e?.points ?? []).map((e) => Number(e?.amount ?? e) || 0).slice(-44);
		if (!n.length) return F`<div class="empty-state">Pas d'historique de distribution pour cette anomalie.</div>`;
		let r = {
			top: 16,
			right: 16,
			bottom: 24,
			left: 54
		}, i = 860 - r.left - r.right, a = 240 - r.top - r.bottom, o = Number(e?.median) || 0, s = Number(e?.low) || 0, c = Number(t?.amount) || 0, l = Math.max(...n, o, c, 1), u = 10 ** Math.floor(Math.log10(l)) / 2 || 1, d = Math.ceil(l / u) * u, f = [
			0,
			.25,
			.5,
			.75,
			1
		].map((e) => d * e), p = n.length, m = (e) => r.left + (p === 1 ? i / 2 : e / (p - 1) * i), h = (e) => r.top + a - Math.min(e, d) / d * a, g = Math.ceil(p / 22);
		return F`
      <div class="chart-wrap">
        <svg viewBox="0 0 ${860} ${240}" width="100%" height="${240}" xmlns="http://www.w3.org/2000/svg">
          ${f.map((e) => I`
            <line x1=${r.left} x2=${860 - r.right} y1=${h(e)} y2=${h(e)} stroke="var(--w-border)" stroke-width="1"></line>
            <text x=${r.left - 8} y=${h(e) + 4} font-size="10" fill="var(--w-muted)" text-anchor="end">${Math.round(e).toLocaleString("fr-FR")}</text>
          `)}
          ${o > 0 ? I`<line x1=${r.left} x2=${860 - r.right} y1=${h(o)} y2=${h(o)} stroke="var(--w-orange)" stroke-width="1.5" stroke-dasharray="4 4"></line>` : R}
          ${s > 0 ? I`<line x1=${r.left} x2=${860 - r.right} y1=${h(s)} y2=${h(s)} stroke="var(--w-red)" stroke-width="1.5" stroke-dasharray="4 4"></line>` : R}
          ${n.map((e, t) => {
			let n = m(t), r = h(e), i = e >= c && c > 0;
			return I`<path d="M ${n} ${r - 5} L ${n + 5} ${r} L ${n} ${r + 5} L ${n - 5} ${r} Z" fill=${i ? "var(--w-red)" : "var(--w-orange)"} opacity=${i ? "1" : "0.85"}></path>`;
		})}
          ${n.map((e, t) => t % g === 0 ? I`<text x=${m(t)} y=${233} font-size="9" fill="var(--w-muted)" text-anchor="middle">${t + 1}</text>` : R)}
        </svg>
      </div>
      <div class="legend">
        <span class="legend-item"><span class="legend-swatch" style="border-color:var(--w-orange)"></span> Médiane de référence</span>
        <span class="legend-item"><span class="legend-swatch" style="border-color:var(--w-red)"></span> Seuil habituel</span>
      </div>
    `;
	}
	renderDetail(e, t, n) {
		let r = this.feedbackState.id === e.id ? this.feedbackState : {
			status: "",
			message: "",
			decision: ""
		}, i = r.status === "loading", a = Number(e.maxAcceptable) && Number(e.referenceMu) ? Number(e.maxAcceptable) - Number(e.referenceMu) : null, o = r.status === "success" ? r.decision === "REJECTED" ? "reject" : "confirm" : r.status === "error" ? "error" : "";
		return F`
      <section class="detail-panel">
        <div class="d-card group-card">
          <div class="group-header">
            <div>
              <div class="eyebrow">GROUPE</div>
              <h2 class="group-title">${e.label}</h2>
            </div>
            <button class="close-btn" title="Fermer" ?disabled=${n} @click=${() => this.deselect()}>&#10005;</button>
          </div>
          <div class="group-grid">
            <div><div class="stat-label">Identifiant</div><div class="stat-value mono" title=${e.id}>${e.id}</div></div>
            <div><div class="stat-label">Montant détecté</div><div class="stat-value">${Y(e.amount)}</div></div>
            <div><div class="stat-label">Score</div><div class="stat-value red">${X(e.score)}%</div></div>
            <div><div class="stat-label">Médiane référence</div><div class="stat-value">${Y(t?.median ?? e.referenceMu)}</div></div>
            <div><div class="stat-label">Écart habituel</div><div class="stat-value">${a == null ? "-" : Y(a)}</div></div>
            <div><div class="stat-label">Date</div><div class="stat-value blue">${Ve(e.date)}</div></div>
          </div>
        </div>

        <div class="d-card chart-card">
          <div class="chart-title"><span class="ic">&#8599;</span> Répartition des montants — zone habituelle</div>
          ${this.renderChart(t, e)}
        </div>

        <div class="d-card decision-card">
          <div class="decision-top">
            <div>
              <div class="decision-title">DÉCISION</div>
              <div class="decision-sub">${e.explanation || "Validez le signal pour améliorer le seuil IA."}</div>
            </div>
          </div>
          <div class="decision-buttons">
            <button class="decision-btn confirm ${r.decision === "CONFIRMED" && r.status === "success" ? "selected" : ""}" ?disabled=${i || n} @click=${() => this.sendFeedback("CONFIRMED")}>
              <span class="ico">&#10003;</span>
              <span><div class="label">Confirmer</div><div class="sub">Anomalie réelle</div></span>
            </button>
            <button class="decision-btn reject ${r.decision === "REJECTED" && r.status === "success" ? "selected" : ""}" ?disabled=${i || n} @click=${() => this.sendFeedback("REJECTED")}>
              <span class="ico">&#128737;</span>
              <span><div class="label">Faux positif</div><div class="sub">Seuil à ajuster</div></span>
            </button>
          </div>
          ${r.message ? F`<div class="status-banner ${o}">${r.message}</div>` : R}
        </div>
      </section>
    `;
	}
	render() {
		let e = this.preview, t = e ? Re : this.page?.items ?? [], n = e ? Re[0] : this.selectedAnomaly(), r = e ? ze : this.distribution, i = e ? t.length : this.aggregate?.count ?? this.page?.total ?? t.length, a = e ? t.length : this.page?.total ?? t.length, o = n?.id ?? "";
		return this.renderShell(F`
      <div class="app">
        <section class="list-panel">
          <div class="list-header">
            <div class="list-header-title"><span class="warn">&#9888;</span><span>ANOMALIES</span><span class="count-badge">${i}</span></div>
            <button class="csv-btn" ?disabled=${e || !t.length} @click=${() => this.exportCsv(t)}>&#8681; CSV</button>
          </div>
          <div class="list-scroll">
            ${t.length ? this.renderRows(t, o) : F`<div class="empty-state">Aucune anomalie.</div>`}
            ${!e && t.length && t.length < a ? F`<button class="load-more" ?disabled=${this.loadingMore} @click=${() => this.loadMore()}>${this.loadingMore ? "Chargement…" : `Charger plus (${a - t.length} restantes)`}</button>` : R}
          </div>
        </section>
        ${n ? this.renderDetail(n, r, e) : F`<section class="detail-panel"><div class="d-card"><div class="empty-state">Sélectionnez une anomalie dans la liste pour afficher son détail.</div></div></section>`}
      </div>
    `);
	}
}, Z = () => (/* @__PURE__ */ new Date()).toISOString().slice(0, 10), Ue = (e) => e.target.value, We = (e) => e.type === "number" ? "number" : e.type === "date" ? "date" : "text", Ge = [
	{
		name: "amount",
		label: "Montant",
		type: "number",
		required: !0,
		dimension: !1
	},
	{
		name: "date",
		label: "Date",
		type: "date",
		required: !0,
		dimension: !1
	},
	{
		name: "cost_center",
		label: "Centre de coût",
		type: "text",
		required: !0,
		dimension: !0
	}
], Ke = {
	amount: "10000",
	date: Z(),
	cost_center: "CC-NORD"
}, qe = {
	score: 82,
	severity: "ALERTE",
	anomalyType: "Montant inhabituel",
	referenceMu: 8200,
	maxAcceptable: 9020,
	explanation: "Le montant dépasse d'environ 22 % la moyenne apprise pour cette série."
}, Je = class extends K {
	static properties = {
		...K.properties,
		schema: { state: !0 },
		form: { state: !0 },
		result: { state: !0 }
	};
	constructor() {
		super("AnomalyIQ score checker"), this.schema = null, this.form = {}, this.result = null;
	}
	async loadData() {
		if (!this.preview) {
			if (!this.token) {
				this.error = "Missing ERP-signed widget JWT.";
				return;
			}
			this.loading = !0, this.error = "";
			try {
				let e = await this.apiFetch("/score-check/schema"), t = Array.isArray(e) ? e : e?.fields ?? [], n = {};
				t.forEach((e) => {
					n[e.name] = e.type === "date" ? Z() : "";
				}), this.schema = t, this.form = n;
			} catch (e) {
				this.error = e instanceof Error ? e.message : "Unable to load the score form.";
			} finally {
				this.loading = !1;
			}
		}
	}
	setField(e, t) {
		this.form = {
			...this.form,
			[e]: t
		};
	}
	buildDocument() {
		let e = this.schema ?? [], t = {
			amount: 0,
			date: Z(),
			sourceStatus: "",
			extraFields: {}
		};
		for (let n of e) {
			let e = this.form[n.name];
			n.name === "amount" ? t.amount = e ? Number(e) : 0 : n.name === "date" ? t.date = e || Z() : n.name === "status" ? t.sourceStatus = e || "" : n.dimension && (t.extraFields[n.name] = e == null ? "" : String(e));
		}
		return t;
	}
	async runScore() {
		if (await this.resolveToken(), !this.token) {
			this.error = "Missing ERP-signed widget JWT.";
			return;
		}
		this.loading = !0, this.error = "", this.result = null;
		try {
			this.result = Me(await this.apiFetch("/score-check", {
				method: "POST",
				body: JSON.stringify(this.buildDocument())
			}));
		} catch (e) {
			this.error = e instanceof Error ? e.message : "Unable to run score check.";
		} finally {
			this.loading = !1;
		}
	}
	renderFields(e, t) {
		return e.length ? e.map((e) => F`
      <input
        aria-label=${e.label}
        type=${We(e)}
        .value=${t[e.name] ?? ""}
        placeholder=${e.label}
        ?disabled=${this.preview}
        @input=${(t) => this.setField(e.name, Ue(t))}
      />
    `) : F`<div class="message">Aucun champ configuré pour ce pipeline.</div>`;
	}
	render() {
		let e = this.preview ? Ge : this.schema ?? [], t = this.preview ? Ke : this.form, n = this.preview ? qe : this.result, r = n?.explanation ? F`<p class="meta">${n.explanation}</p>` : R, i = n ? F`
      <div class="result">
        <div class="gauge" style="background:${Ne(n.severity)}">${Math.round(Number(n.score) || 0)}</div>
        <div class="main">
          <div class="title">${n.severity ?? "NORMAL"}</div>
          <div class="meta">${n.anomalyType ?? "No anomaly type"}</div>
          <div class="meta">Reference ${Y(n.referenceMu)} · Max ${Y(n.maxAcceptable)}</div>
        </div>
      </div>
      ${r}
    ` : R;
		return this.renderShell(F`
      <div class="grid">${this.renderFields(e, t)}</div>
      <button class="primary-action" type="button" ?disabled=${this.loading || this.preview} @click=${() => this.runScore()}>${this.loading ? "Checking..." : "Run score"}</button>
      ${i}
    `);
	}
};
//#endregion
//#region src/features/widgets/embed/src/index.js
function Q(e, t) {
	customElements.get(e) || customElements.define(e, t);
}
function $() {
	Q("anomaly-alerts-workspace", Ie), Q("anomaly-anomalies-workspace", He), Q("anomaly-score-checker", Je);
}
function Ye(e = {}) {
	we(e), $();
}
$();
//#endregion
export { Ie as AlertsWidget, He as AnomaliesWidget, Je as ScoreWidget, we as configureAnomalyWidgets, $ as registerAnomalyWidgets, Ye as setupAnomalyWidgets };
