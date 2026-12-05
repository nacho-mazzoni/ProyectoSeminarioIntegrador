const imageMap: Record<string, string> = {
  "1/4": "/assets/products/pot1-4Kg.webp",
  "1/2": "/assets/products/pote1-2Kg.webp",
  "1kg": "/assets/products/pote1Kg.webp",
  "1 kg": "/assets/products/pote1Kg.webp",
  "cucurucho": "/assets/products/heladosporgusto.webp",
  "palito de crema": "/assets/products/palitodecrema.webp",
  "palito de agua": "/assets/products/palitodeagua.webp",
  "palito": "/assets/products/heladosporgusto.webp",
  "pote": "/assets/products/pote1Kg.webp",
  "postre especial": "/assets/products/postreespecial.webp",
  "postre": "/assets/products/heladosporgusto.webp",
};

const fallbackImage = "/assets/products/heladosporgusto.webp";

export function getProductImage(productName: string): string {
  const lower = productName.toLowerCase();
  for (const [keyword, img] of Object.entries(imageMap)) {
    if (lower.includes(keyword)) return img;
  }
  return fallbackImage;
}
