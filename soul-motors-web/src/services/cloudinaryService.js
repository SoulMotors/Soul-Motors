// Servicio de subida de imágenes de inventario a Cloudinary.
//
// Usa fetch nativo + FormData con un upload preset NO firmado, por lo que NO requiere la
// instancia Axios autenticada del proyecto ni expone ningún API_SECRET. La única
// configuración necesaria son las variables de entorno de Vite:
//
//   VITE_CLOUDINARY_CLOUD_NAME   (obligatoria; la provee Leider)
//   VITE_CLOUDINARY_UPLOAD_PRESET (por defecto 'soulmotors_piezas')

const CLOUD_NAME = import.meta.env.VITE_CLOUDINARY_CLOUD_NAME
const UPLOAD_PRESET = import.meta.env.VITE_CLOUDINARY_UPLOAD_PRESET || 'soulmotors_piezas'

export const TIPOS_IMAGEN_PERMITIDOS = ['image/jpeg', 'image/png', 'image/webp']
export const TAMANO_MAX_IMAGEN = 2 * 1024 * 1024 // 2 MB

// Devuelve un mensaje de error si el archivo no es válido, o '' si lo es.
export function validarImagenPieza(archivo) {
  if (!archivo) return 'Selecciona una imagen.'
  if (!TIPOS_IMAGEN_PERMITIDOS.includes(archivo.type)) {
    return 'Formato no válido. Usa JPG, PNG o WEBP.'
  }
  if (archivo.size > TAMANO_MAX_IMAGEN) {
    return 'La imagen supera el máximo permitido de 2 MB.'
  }
  return ''
}

export function cloudinaryConfigurado() {
  return Boolean(CLOUD_NAME)
}

// Sube una imagen de pieza a Cloudinary y devuelve su secure_url.
// Propaga los errores reales (validación, configuración o respuesta de Cloudinary).
export async function subirImagenPieza(archivo) {
  const motivo = validarImagenPieza(archivo)
  if (motivo) throw new Error(motivo)
  if (!CLOUD_NAME) {
    throw new Error('Cloudinary no está configurado (falta VITE_CLOUDINARY_CLOUD_NAME).')
  }

  const form = new FormData()
  form.append('file', archivo)
  form.append('upload_preset', UPLOAD_PRESET)

  let resp
  try {
    resp = await fetch(`https://api.cloudinary.com/v1_1/${CLOUD_NAME}/image/upload`, {
      method: 'POST',
      body: form
    })
  } catch (err) {
    throw new Error('No se pudo conectar con Cloudinary. Verifica tu conexión e inténtalo de nuevo.')
  }

  const data = await resp.json().catch(() => ({}))
  if (!resp.ok) {
    throw new Error(data?.error?.message || `Error al subir la imagen (HTTP ${resp.status}).`)
  }
  if (!data?.secure_url) {
    throw new Error('Cloudinary no devolvió una URL segura para la imagen.')
  }
  return data.secure_url
}
