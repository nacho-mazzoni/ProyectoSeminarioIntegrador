-- V1: esquema inicial de Rumba Habana.
-- Generado con pg_dump --schema-only desde la base real (incluye max_bochas,
-- precio_por_bocha y cantidad_bochas, que faltaban en infra/postgres/init/01_schema.sql).
-- NO EDITAR: los cambios de esquema van en una migracion nueva (V2__..., V3__...).
-- Unica excepcion (14 dic 2026): se quito detalle_pedido.cantidad_bochas, que el dump traia de
-- antemano y que agrega V9; con ella una base vacia (produccion) no podia migrar. Ninguna base con
-- datos aplico este V1 (desarrollo arranca en 1.1); la de tests se recrea.

--
-- PostgreSQL database dump
--

-- Dumped from database version 18.6 (Debian 18.6-1.pgdg13+2)
-- Dumped by pg_dump version 18.6 (Debian 18.6-1.pgdg13+2)

--
-- Name: trigger_set_updated_at(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.trigger_set_updated_at() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$;

--
-- Name: adicional; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.adicional (
    id_adicional bigint NOT NULL,
    nombre character varying(150) NOT NULL,
    precio_extra numeric(10,2) DEFAULT 0 NOT NULL,
    disponible boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: adicional_id_adicional_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.adicional_id_adicional_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: adicional_id_adicional_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.adicional_id_adicional_seq OWNED BY public.adicional.id_adicional;

--
-- Name: carrito; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.carrito (
    id_carrito bigint NOT NULL,
    id_cliente bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: carrito_id_carrito_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.carrito_id_carrito_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: carrito_id_carrito_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.carrito_id_carrito_seq OWNED BY public.carrito.id_carrito;

--
-- Name: carrito_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.carrito_item (
    id_item bigint NOT NULL,
    id_carrito bigint NOT NULL,
    id_producto bigint NOT NULL,
    cantidad integer DEFAULT 1 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    cantidad_bochas integer,
    CONSTRAINT carrito_item_cantidad_check CHECK ((cantidad > 0))
);

--
-- Name: carrito_item_adicional; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.carrito_item_adicional (
    id_item bigint NOT NULL,
    id_adicional bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: carrito_item_id_item_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.carrito_item_id_item_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: carrito_item_id_item_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.carrito_item_id_item_seq OWNED BY public.carrito_item.id_item;

--
-- Name: carrito_item_sabor; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.carrito_item_sabor (
    id_item bigint NOT NULL,
    id_sabor bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: categoria; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.categoria (
    id_categoria bigint NOT NULL,
    nombre character varying(100) NOT NULL,
    requiere_sabores boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: categoria_id_categoria_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.categoria_id_categoria_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: categoria_id_categoria_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.categoria_id_categoria_seq OWNED BY public.categoria.id_categoria;

--
-- Name: cliente; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.cliente (
    id_usuario bigint NOT NULL,
    telefono character varying(50),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: detalle_pedido; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_pedido (
    id_detalle bigint NOT NULL,
    cantidad integer NOT NULL,
    precio_unit_hist numeric(10,2) NOT NULL,
    id_pedido bigint NOT NULL,
    id_producto bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT detalle_pedido_cantidad_check CHECK ((cantidad > 0))
);

--
-- Name: detalle_pedido_adicional; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_pedido_adicional (
    id_detalle bigint NOT NULL,
    id_adicional bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: detalle_pedido_id_detalle_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.detalle_pedido_id_detalle_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: detalle_pedido_id_detalle_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.detalle_pedido_id_detalle_seq OWNED BY public.detalle_pedido.id_detalle;

--
-- Name: detalle_pedido_sabor; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_pedido_sabor (
    id_detalle bigint NOT NULL,
    id_sabor bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: direccion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.direccion (
    id_direccion bigint NOT NULL,
    calle character varying(200) NOT NULL,
    numero character varying(20) NOT NULL,
    ciudad character varying(100) NOT NULL,
    referencia text,
    id_usuario bigint NOT NULL,
    id_zona bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: direccion_id_direccion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.direccion_id_direccion_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: direccion_id_direccion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.direccion_id_direccion_seq OWNED BY public.direccion.id_direccion;

--
-- Name: historial_estado; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.historial_estado (
    id_hist bigint NOT NULL,
    fecha_hora timestamp with time zone DEFAULT now() NOT NULL,
    estado character varying(50) NOT NULL,
    notas text,
    id_pedido bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: historial_estado_id_hist_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.historial_estado_id_hist_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: historial_estado_id_hist_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.historial_estado_id_hist_seq OWNED BY public.historial_estado.id_hist;

--
-- Name: pago; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pago (
    id_pago bigint NOT NULL,
    monto numeric(10,2) NOT NULL,
    fecha_pago timestamp with time zone DEFAULT now() NOT NULL,
    metodo_pago character varying(50) NOT NULL,
    estado_pago character varying(50) DEFAULT 'pendiente'::character varying NOT NULL,
    id_pedido bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: pago_id_pago_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.pago_id_pago_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: pago_id_pago_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.pago_id_pago_seq OWNED BY public.pago.id_pago;

--
-- Name: pedido; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pedido (
    id_pedido bigint NOT NULL,
    fecha timestamp with time zone DEFAULT now() NOT NULL,
    total numeric(10,2) NOT NULL,
    metodo_entrega character varying(50) NOT NULL,
    id_cliente bigint NOT NULL,
    id_direccion bigint,
    id_promocion bigint,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: pedido_id_pedido_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.pedido_id_pedido_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: pedido_id_pedido_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.pedido_id_pedido_seq OWNED BY public.pedido.id_pedido;

--
-- Name: producto; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.producto (
    id_producto bigint NOT NULL,
    nombre character varying(150) NOT NULL,
    stock_envases integer DEFAULT 0 NOT NULL,
    precio_base numeric(10,2) NOT NULL,
    max_sabores integer DEFAULT 0 NOT NULL,
    id_categoria bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    max_bochas integer,
    precio_por_bocha numeric(10,2)
);

--
-- Name: producto_id_producto_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.producto_id_producto_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: producto_id_producto_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.producto_id_producto_seq OWNED BY public.producto.id_producto;

--
-- Name: producto_sabor; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.producto_sabor (
    id_producto bigint NOT NULL,
    id_sabor bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: promocion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.promocion (
    id_promocion bigint NOT NULL,
    codigo character varying(50) NOT NULL,
    porc_desc numeric(5,2) NOT NULL,
    activa boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    descripcion text,
    fecha_inicio timestamp with time zone,
    fecha_fin timestamp with time zone
);

--
-- Name: promocion_id_promocion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.promocion_id_promocion_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: promocion_id_promocion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.promocion_id_promocion_seq OWNED BY public.promocion.id_promocion;

--
-- Name: rol; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rol (
    id_rol bigint NOT NULL,
    nombre_rol character varying(100) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: rol_id_rol_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.rol_id_rol_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: rol_id_rol_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.rol_id_rol_seq OWNED BY public.rol.id_rol;

--
-- Name: sabor; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.sabor (
    id_sabor bigint NOT NULL,
    nombre character varying(150) NOT NULL,
    stock_baldes integer DEFAULT 0 NOT NULL,
    disponible boolean DEFAULT true NOT NULL,
    cap_balde character varying(50),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: sabor_id_sabor_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.sabor_id_sabor_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: sabor_id_sabor_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.sabor_id_sabor_seq OWNED BY public.sabor.id_sabor;

--
-- Name: usuario; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.usuario (
    id_usuario bigint NOT NULL,
    email character varying(255) NOT NULL,
    clave character varying(255) NOT NULL,
    activo boolean DEFAULT true NOT NULL,
    id_rol bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: usuario_id_usuario_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.usuario_id_usuario_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: usuario_id_usuario_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.usuario_id_usuario_seq OWNED BY public.usuario.id_usuario;

--
-- Name: zona_envio; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.zona_envio (
    id_zona bigint NOT NULL,
    nombre_zona character varying(100) NOT NULL,
    costo_envio numeric(10,2) DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: zona_envio_id_zona_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.zona_envio_id_zona_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

--
-- Name: zona_envio_id_zona_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.zona_envio_id_zona_seq OWNED BY public.zona_envio.id_zona;

--
-- Name: adicional id_adicional; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.adicional ALTER COLUMN id_adicional SET DEFAULT nextval('public.adicional_id_adicional_seq'::regclass);

--
-- Name: carrito id_carrito; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito ALTER COLUMN id_carrito SET DEFAULT nextval('public.carrito_id_carrito_seq'::regclass);

--
-- Name: carrito_item id_item; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item ALTER COLUMN id_item SET DEFAULT nextval('public.carrito_item_id_item_seq'::regclass);

--
-- Name: categoria id_categoria; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.categoria ALTER COLUMN id_categoria SET DEFAULT nextval('public.categoria_id_categoria_seq'::regclass);

--
-- Name: detalle_pedido id_detalle; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido ALTER COLUMN id_detalle SET DEFAULT nextval('public.detalle_pedido_id_detalle_seq'::regclass);

--
-- Name: direccion id_direccion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.direccion ALTER COLUMN id_direccion SET DEFAULT nextval('public.direccion_id_direccion_seq'::regclass);

--
-- Name: historial_estado id_hist; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.historial_estado ALTER COLUMN id_hist SET DEFAULT nextval('public.historial_estado_id_hist_seq'::regclass);

--
-- Name: pago id_pago; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago ALTER COLUMN id_pago SET DEFAULT nextval('public.pago_id_pago_seq'::regclass);

--
-- Name: pedido id_pedido; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido ALTER COLUMN id_pedido SET DEFAULT nextval('public.pedido_id_pedido_seq'::regclass);

--
-- Name: producto id_producto; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto ALTER COLUMN id_producto SET DEFAULT nextval('public.producto_id_producto_seq'::regclass);

--
-- Name: promocion id_promocion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.promocion ALTER COLUMN id_promocion SET DEFAULT nextval('public.promocion_id_promocion_seq'::regclass);

--
-- Name: rol id_rol; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rol ALTER COLUMN id_rol SET DEFAULT nextval('public.rol_id_rol_seq'::regclass);

--
-- Name: sabor id_sabor; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sabor ALTER COLUMN id_sabor SET DEFAULT nextval('public.sabor_id_sabor_seq'::regclass);

--
-- Name: usuario id_usuario; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario ALTER COLUMN id_usuario SET DEFAULT nextval('public.usuario_id_usuario_seq'::regclass);

--
-- Name: zona_envio id_zona; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.zona_envio ALTER COLUMN id_zona SET DEFAULT nextval('public.zona_envio_id_zona_seq'::regclass);

--
-- Name: adicional adicional_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.adicional
    ADD CONSTRAINT adicional_pkey PRIMARY KEY (id_adicional);

--
-- Name: carrito_item carrito_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item
    ADD CONSTRAINT carrito_item_pkey PRIMARY KEY (id_item);

--
-- Name: carrito carrito_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito
    ADD CONSTRAINT carrito_pkey PRIMARY KEY (id_carrito);

--
-- Name: categoria categoria_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.categoria
    ADD CONSTRAINT categoria_pkey PRIMARY KEY (id_categoria);

--
-- Name: cliente cliente_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cliente
    ADD CONSTRAINT cliente_pkey PRIMARY KEY (id_usuario);

--
-- Name: detalle_pedido detalle_pedido_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_pkey PRIMARY KEY (id_detalle);

--
-- Name: direccion direccion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.direccion
    ADD CONSTRAINT direccion_pkey PRIMARY KEY (id_direccion);

--
-- Name: historial_estado historial_estado_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.historial_estado
    ADD CONSTRAINT historial_estado_pkey PRIMARY KEY (id_hist);

--
-- Name: pago pago_id_pedido_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago
    ADD CONSTRAINT pago_id_pedido_key UNIQUE (id_pedido);

--
-- Name: pago pago_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago
    ADD CONSTRAINT pago_pkey PRIMARY KEY (id_pago);

--
-- Name: pedido pedido_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT pedido_pkey PRIMARY KEY (id_pedido);

--
-- Name: carrito_item_adicional pk_carrito_item_adicional; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item_adicional
    ADD CONSTRAINT pk_carrito_item_adicional PRIMARY KEY (id_item, id_adicional);

--
-- Name: carrito_item_sabor pk_carrito_item_sabor; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item_sabor
    ADD CONSTRAINT pk_carrito_item_sabor PRIMARY KEY (id_item, id_sabor);

--
-- Name: detalle_pedido_adicional pk_detalle_pedido_adicional; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido_adicional
    ADD CONSTRAINT pk_detalle_pedido_adicional PRIMARY KEY (id_detalle, id_adicional);

--
-- Name: detalle_pedido_sabor pk_detalle_pedido_sabor; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido_sabor
    ADD CONSTRAINT pk_detalle_pedido_sabor PRIMARY KEY (id_detalle, id_sabor);

--
-- Name: producto_sabor pk_producto_sabor; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_sabor
    ADD CONSTRAINT pk_producto_sabor PRIMARY KEY (id_producto, id_sabor);

--
-- Name: producto producto_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto
    ADD CONSTRAINT producto_pkey PRIMARY KEY (id_producto);

--
-- Name: promocion promocion_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.promocion
    ADD CONSTRAINT promocion_codigo_key UNIQUE (codigo);

--
-- Name: promocion promocion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.promocion
    ADD CONSTRAINT promocion_pkey PRIMARY KEY (id_promocion);

--
-- Name: rol rol_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rol
    ADD CONSTRAINT rol_pkey PRIMARY KEY (id_rol);

--
-- Name: sabor sabor_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.sabor
    ADD CONSTRAINT sabor_pkey PRIMARY KEY (id_sabor);

--
-- Name: usuario usuario_email_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_email_key UNIQUE (email);

--
-- Name: usuario usuario_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_pkey PRIMARY KEY (id_usuario);

--
-- Name: zona_envio zona_envio_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.zona_envio
    ADD CONSTRAINT zona_envio_pkey PRIMARY KEY (id_zona);

--
-- Name: idx_detalle_pedido; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_detalle_pedido ON public.detalle_pedido USING btree (id_pedido);

--
-- Name: idx_direccion_usuario; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_direccion_usuario ON public.direccion USING btree (id_usuario);

--
-- Name: idx_direccion_zona; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_direccion_zona ON public.direccion USING btree (id_zona);

--
-- Name: idx_historial_pedido; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_historial_pedido ON public.historial_estado USING btree (id_pedido);

--
-- Name: idx_pedido_cliente; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pedido_cliente ON public.pedido USING btree (id_cliente);

--
-- Name: idx_pedido_fecha; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pedido_fecha ON public.pedido USING btree (fecha);

--
-- Name: idx_producto_categoria; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_producto_categoria ON public.producto USING btree (id_categoria);

--
-- Name: idx_usuario_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_usuario_email ON public.usuario USING btree (email);

--
-- Name: adicional trg_adicional_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_adicional_updated_at BEFORE UPDATE ON public.adicional FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: carrito_item trg_carrito_item_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_carrito_item_updated_at BEFORE UPDATE ON public.carrito_item FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: carrito trg_carrito_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_carrito_updated_at BEFORE UPDATE ON public.carrito FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: categoria trg_categoria_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_categoria_updated_at BEFORE UPDATE ON public.categoria FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: cliente trg_cliente_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_cliente_updated_at BEFORE UPDATE ON public.cliente FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: detalle_pedido trg_detalle_pedido_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_detalle_pedido_updated_at BEFORE UPDATE ON public.detalle_pedido FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: direccion trg_direccion_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_direccion_updated_at BEFORE UPDATE ON public.direccion FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: historial_estado trg_historial_estado_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_historial_estado_updated_at BEFORE UPDATE ON public.historial_estado FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: pago trg_pago_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_pago_updated_at BEFORE UPDATE ON public.pago FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: pedido trg_pedido_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_pedido_updated_at BEFORE UPDATE ON public.pedido FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: producto trg_producto_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_producto_updated_at BEFORE UPDATE ON public.producto FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: promocion trg_promocion_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_promocion_updated_at BEFORE UPDATE ON public.promocion FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: rol trg_rol_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_rol_updated_at BEFORE UPDATE ON public.rol FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: sabor trg_sabor_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_sabor_updated_at BEFORE UPDATE ON public.sabor FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: usuario trg_usuario_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_usuario_updated_at BEFORE UPDATE ON public.usuario FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: zona_envio trg_zona_envio_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_zona_envio_updated_at BEFORE UPDATE ON public.zona_envio FOR EACH ROW WHEN ((old.* IS DISTINCT FROM new.*)) EXECUTE FUNCTION public.trigger_set_updated_at();

--
-- Name: carrito fk_carrito_cliente; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito
    ADD CONSTRAINT fk_carrito_cliente FOREIGN KEY (id_cliente) REFERENCES public.cliente(id_usuario);

--
-- Name: carrito_item fk_ci_carrito; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item
    ADD CONSTRAINT fk_ci_carrito FOREIGN KEY (id_carrito) REFERENCES public.carrito(id_carrito) ON DELETE CASCADE;

--
-- Name: carrito_item fk_ci_producto; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item
    ADD CONSTRAINT fk_ci_producto FOREIGN KEY (id_producto) REFERENCES public.producto(id_producto);

--
-- Name: carrito_item_adicional fk_cia_adicional; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item_adicional
    ADD CONSTRAINT fk_cia_adicional FOREIGN KEY (id_adicional) REFERENCES public.adicional(id_adicional);

--
-- Name: carrito_item_adicional fk_cia_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item_adicional
    ADD CONSTRAINT fk_cia_item FOREIGN KEY (id_item) REFERENCES public.carrito_item(id_item) ON DELETE CASCADE;

--
-- Name: carrito_item_sabor fk_cis_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item_sabor
    ADD CONSTRAINT fk_cis_item FOREIGN KEY (id_item) REFERENCES public.carrito_item(id_item) ON DELETE CASCADE;

--
-- Name: carrito_item_sabor fk_cis_sabor; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carrito_item_sabor
    ADD CONSTRAINT fk_cis_sabor FOREIGN KEY (id_sabor) REFERENCES public.sabor(id_sabor);

--
-- Name: cliente fk_cliente_usuario; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cliente
    ADD CONSTRAINT fk_cliente_usuario FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);

--
-- Name: detalle_pedido fk_detalle_pedido; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido
    ADD CONSTRAINT fk_detalle_pedido FOREIGN KEY (id_pedido) REFERENCES public.pedido(id_pedido);

--
-- Name: detalle_pedido fk_detalle_producto; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido
    ADD CONSTRAINT fk_detalle_producto FOREIGN KEY (id_producto) REFERENCES public.producto(id_producto);

--
-- Name: direccion fk_direccion_cliente; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.direccion
    ADD CONSTRAINT fk_direccion_cliente FOREIGN KEY (id_usuario) REFERENCES public.cliente(id_usuario);

--
-- Name: direccion fk_direccion_zona; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.direccion
    ADD CONSTRAINT fk_direccion_zona FOREIGN KEY (id_zona) REFERENCES public.zona_envio(id_zona);

--
-- Name: detalle_pedido_adicional fk_dpa_adicional; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido_adicional
    ADD CONSTRAINT fk_dpa_adicional FOREIGN KEY (id_adicional) REFERENCES public.adicional(id_adicional);

--
-- Name: detalle_pedido_adicional fk_dpa_detalle; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido_adicional
    ADD CONSTRAINT fk_dpa_detalle FOREIGN KEY (id_detalle) REFERENCES public.detalle_pedido(id_detalle) ON DELETE CASCADE;

--
-- Name: detalle_pedido_sabor fk_dps_detalle; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido_sabor
    ADD CONSTRAINT fk_dps_detalle FOREIGN KEY (id_detalle) REFERENCES public.detalle_pedido(id_detalle) ON DELETE CASCADE;

--
-- Name: detalle_pedido_sabor fk_dps_sabor; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido_sabor
    ADD CONSTRAINT fk_dps_sabor FOREIGN KEY (id_sabor) REFERENCES public.sabor(id_sabor);

--
-- Name: historial_estado fk_historial_pedido; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.historial_estado
    ADD CONSTRAINT fk_historial_pedido FOREIGN KEY (id_pedido) REFERENCES public.pedido(id_pedido);

--
-- Name: pago fk_pago_pedido; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago
    ADD CONSTRAINT fk_pago_pedido FOREIGN KEY (id_pedido) REFERENCES public.pedido(id_pedido);

--
-- Name: pedido fk_pedido_cliente; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT fk_pedido_cliente FOREIGN KEY (id_cliente) REFERENCES public.cliente(id_usuario);

--
-- Name: pedido fk_pedido_direccion; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT fk_pedido_direccion FOREIGN KEY (id_direccion) REFERENCES public.direccion(id_direccion);

--
-- Name: pedido fk_pedido_promocion; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT fk_pedido_promocion FOREIGN KEY (id_promocion) REFERENCES public.promocion(id_promocion);

--
-- Name: producto fk_producto_categoria; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto
    ADD CONSTRAINT fk_producto_categoria FOREIGN KEY (id_categoria) REFERENCES public.categoria(id_categoria);

--
-- Name: producto_sabor fk_producto_sabor_producto; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_sabor
    ADD CONSTRAINT fk_producto_sabor_producto FOREIGN KEY (id_producto) REFERENCES public.producto(id_producto) ON DELETE CASCADE;

--
-- Name: producto_sabor fk_producto_sabor_sabor; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_sabor
    ADD CONSTRAINT fk_producto_sabor_sabor FOREIGN KEY (id_sabor) REFERENCES public.sabor(id_sabor) ON DELETE CASCADE;

--
-- Name: usuario fk_usuario_rol; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT fk_usuario_rol FOREIGN KEY (id_rol) REFERENCES public.rol(id_rol);

--
-- PostgreSQL database dump complete
--
